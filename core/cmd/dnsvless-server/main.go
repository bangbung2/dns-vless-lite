package main

import (
	"context"
	"dnsvlesslite/dns"
	"dnsvlesslite/server"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"net"
	"net/url"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"
)

const version = "0.3.1"

func main() { os.Exit(run()) }
func run() int {
	config := flag.String("config", "/etc/dns-vless-server/config.json", "private JSON config")
	check := flag.Bool("check", false, "validate config without opening ports")
	profile := flag.Bool("profile", false, "print private client profile; do not post it publicly")
	qtype := flag.String("qtype", "SPF", "profile QTYPE")
	account := flag.String("account", "", "named account UUID for private profile output")
	resolver := flag.String("resolver", "", "profile recursive resolver; default: listen IPv4:53")
	profileDomain := flag.String("domain", "", "profile tunnel domain; default: primary zone")
	showVersion := flag.Bool("version", false, "print version")
	flag.Parse()
	if *showVersion {
		fmt.Println("DNS VLESS Server", version)
		return 0
	}
	f, e := os.Open(*config)
	if e != nil {
		fmt.Fprintln(os.Stderr, "Cannot read private server config")
		return 2
	}
	defer f.Close()
	var cfg server.Config
	dec := json.NewDecoder(io.LimitReader(f, 65536))
	dec.DisallowUnknownFields()
	if e = dec.Decode(&cfg); e != nil {
		fmt.Fprintln(os.Stderr, "Invalid server config JSON")
		return 2
	}
	var extra any
	if dec.Decode(&extra) != io.EOF {
		fmt.Fprintln(os.Stderr, "Unexpected trailing config data")
		return 2
	}
	cfg.Defaults()
	if e = cfg.Validate(); e != nil {
		fmt.Fprintln(os.Stderr, "Config rejected:", e)
		return 2
	}
	if *check {
		fmt.Println("Config valid:", cfg.Summary())
		return 0
	}
	if *profile {
		kind := strings.ToUpper(*qtype)
		// Record types come from the shared table; the CLI must not carry its
		// own shorter list.
		info, known := dns.QTypeByName(kind)
		ok := known && dns.CanCarry(info.Code)
		resolverText := strings.TrimSpace(*resolver)
		if resolverText == "" {
			listenHost, _, listenErr := net.SplitHostPort(cfg.Listen)
			if listenErr != nil || net.ParseIP(listenHost) == nil || net.ParseIP(listenHost).To4() == nil {
				fmt.Fprintln(os.Stderr, "Cannot derive direct profile resolver from listen address")
				return 2
			}
			resolverText = net.JoinHostPort(listenHost, "53")
		}
		host, port, e := net.SplitHostPort(resolverText)
		if !ok || e != nil || host == "" || strings.Contains(host, ":") {
			fmt.Fprintln(os.Stderr, "Unsupported profile settings")
			return 2
		}
		if _, e = net.LookupPort("udp", port); e != nil {
			fmt.Fprintln(os.Stderr, "Invalid resolver port")
			return 2
		}
		tunnelDomain, nameserver := cfg.Domain, cfg.Nameserver
		if want := strings.TrimSuffix(strings.ToLower(strings.TrimSpace(*profileDomain)), "."); want != "" {
			served := false
			for _, d := range cfg.Domains {
				if strings.TrimSuffix(strings.ToLower(d), ".") == want {
					tunnelDomain, served = d, true
					break
				}
			}
			if !served {
				fmt.Fprintln(os.Stderr, "Domain bukan salah satu zona server:", want)
				return 2
			}
			// The installer names the nameserver dns.<parent of tunnel zone>.
			// Mirror that for extra zones so the profile carries a host that
			// actually exists in the new zone; any other layout is left alone.
			if i := strings.Index(cfg.Domain, "."); i > 0 {
				if parent := strings.TrimSuffix(cfg.Domain[i+1:], "."); strings.HasSuffix(strings.ToLower(cfg.Nameserver), "."+strings.ToLower(parent)) {
					base := cfg.Nameserver[:len(cfg.Nameserver)-len(parent)] + tunnelDomain
					if j := strings.Index(tunnelDomain, "."); j > 0 {
						nameserver = base[:len(cfg.Nameserver)-len(parent)] + tunnelDomain[j+1:]
					}
				}
			}
		}
		accountUUID := cfg.UUID
		if strings.TrimSpace(*account) != "" {
			found := false
			if strings.EqualFold(strings.TrimSpace(*account), "utama") || strings.EqualFold(strings.TrimSpace(*account), cfg.UUID) {
				found = true
			} else {
				for _, a := range cfg.Accounts {
					if strings.EqualFold(a.Name, strings.TrimSpace(*account)) || strings.EqualFold(a.UUID, strings.TrimSpace(*account)) {
						accountUUID = a.UUID
						found = true
						break
					}
				}
			}
			if !found {
				fmt.Fprintln(os.Stderr, "Account tidak ditemukan")
				return 2
			}
		}
		u := url.URL{Scheme: "dnstt", User: url.User(accountUUID), Host: net.JoinHostPort(nameserver, "53"), Fragment: "DNS-VLESS-Own-Server"}
		values := url.Values{"protocol": {"vless"}, "domain": {tunnelDomain}, "dns": {resolverText}, "qtype": {kind}, "transport": {"udp"}, "utls": {"none"}}
		u.RawQuery = values.Encode()
		fmt.Println(u.String())
		return 0
	}
	s, e := server.New(cfg)
	if e != nil {
		fmt.Fprintln(os.Stderr, "Cannot start server; check selected listen IP/port and permissions. Existing DNS services were not changed.")
		return 1
	}
	defer s.Close()
	ctx, cancel := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer cancel()
	fmt.Println("DNS VLESS Server", version, "started.", cfg.Summary())
	go func() {
		ticker := time.NewTicker(30 * time.Second)
		defer ticker.Stop()
		for {
			select {
			case <-ctx.Done():
				return
			case <-ticker.C:
				json.NewEncoder(os.Stdout).Encode(s.Snapshot())
			}
		}
	}()
	if e = s.Run(ctx); e != nil {
		fmt.Fprintln(os.Stderr, "Server stopped unexpectedly")
		return 1
	}
	return 0
}
