// Package server implements the matching DNS/VLESS server independently.
package server

import (
	"dnsvlesslite/dns"
	"encoding/hex"
	"errors"
	"fmt"
	"net"
	"strings"
)

type Account struct {
	Name string `json:"name"`
	UUID string `json:"uuid"`
}

type Config struct {
	Listen    string `json:"listen"`
	AltListen string `json:"altListen"`
	Domain    string `json:"domain"`
	// Domains lists every tunnel zone this instance serves. Domain is kept as
	// the primary (and as the single-zone shorthand); Domains is what the
	// response path actually matches against, so one process can serve several
	// delegated subdomains on the same IP.
	Domains     []string  `json:"domains,omitempty"`
	Nameserver  string    `json:"nameserver"`
	UUID        string    `json:"uuid"`
	Accounts    []Account `json:"accounts,omitempty"`
	MaxUDP      int       `json:"maxUDP"`
	Window      int       `json:"window"`
	MaxSessions int       `json:"maxSessions"`
	MaxStreams  int       `json:"maxStreams"`
	Workers     int       `json:"workers"`
	MaxQPS      int       `json:"maxQPS"`
}

func (c *Config) Defaults() {
	if c.Listen == "" {
		c.Listen = "0.0.0.0:53"
	}
	if c.AltListen == "" {
		c.AltListen = "0.0.0.0:5300"
	}
	if c.MaxUDP == 0 {
		c.MaxUDP = 1232
	}
	if c.Window == 0 {
		c.Window = 8192
	}
	if c.MaxSessions == 0 {
		c.MaxSessions = 16
	}
	if c.MaxStreams == 0 {
		c.MaxStreams = 256
	}
	if c.Workers == 0 {
		c.Workers = 16
	}
	if c.MaxQPS == 0 {
		c.MaxQPS = 20000
	}
	c.Domain = strings.ToLower(strings.TrimSuffix(c.Domain, "."))
	c.Nameserver = strings.ToLower(strings.TrimSuffix(c.Nameserver, "."))
	zoneSeen := make(map[string]bool, len(c.Domains)+1)
	merged := make([]string, 0, len(c.Domains)+1)
	for _, d := range append([]string{c.Domain}, c.Domains...) {
		d = strings.ToLower(strings.TrimSuffix(strings.TrimSpace(d), "."))
		if d == "" || zoneSeen[d] {
			continue
		}
		zoneSeen[d] = true
		merged = append(merged, d)
	}
	c.Domains = merged
	if len(merged) > 0 {
		c.Domain = merged[0]
	}
	for i := range c.Accounts {
		c.Accounts[i].Name = strings.ToLower(strings.TrimSpace(c.Accounts[i].Name))
		c.Accounts[i].UUID = strings.ToLower(strings.TrimSpace(c.Accounts[i].UUID))
	}
}
func (c Config) AuthUUIDs() []string {
	seen := make(map[string]bool)
	out := make([]string, 0, len(c.Accounts)+1)
	add := func(u string) {
		u = strings.ToLower(strings.TrimSpace(u))
		if u != "" && !seen[u] {
			seen[u] = true
			out = append(out, u)
		}
	}
	add(c.UUID)
	for _, a := range c.Accounts {
		add(a.UUID)
	}
	return out
}
func validAccountName(name string) bool {
	if len(name) < 1 || len(name) > 32 {
		return false
	}
	for _, ch := range name {
		if !((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_') {
			return false
		}
	}
	return name[0] != '-'
}
func (c Config) Validate() error {
	if c.Domain == "" || c.Nameserver == "" {
		return errors.New("domain and nameserver are required")
	}
	if len(c.Domains) > 8 {
		return errors.New("maximum 8 tunnel domains")
	}
	zoneNames := append([]string{}, c.Domains...)
	if len(zoneNames) == 0 {
		zoneNames = []string{c.Domain}
	}
	for _, name := range append(zoneNames, c.Nameserver) {
		if len(name) > 253 || !strings.Contains(name, ".") {
			return errors.New("invalid DNS name")
		}
		for _, label := range strings.Split(name, ".") {
			if len(label) == 0 || len(label) > 63 || label[0] == '-' || label[len(label)-1] == '-' {
				return errors.New("invalid DNS label")
			}
			for _, ch := range label {
				if !(ch >= 'a' && ch <= 'z' || ch >= '0' && ch <= '9' || ch == '-') {
					return errors.New("use ASCII DNS names")
				}
			}
		}
		if _, e := dns.ParseName(name); e != nil {
			return errors.New("invalid DNS name")
		}
	}
	for _, domain := range zoneNames {
		if c.Nameserver == domain || strings.HasSuffix(c.Nameserver, "."+domain) {
			return errors.New("nameserver host must be outside the delegated tunnel subdomain")
		}
		zone, _ := dns.ParseName(domain)
		capacity := 254
		for _, label := range zone {
			capacity -= len(label) + 1
		}
		if (capacity*63/64)*5/8-13 < 80 {
			return errors.New("tunnel domain is too long for client: " + domain)
		}
	}
	if !validUUID(c.UUID) {
		return errors.New("invalid account UUID")
	}
	if len(c.Accounts) > 16 {
		return errors.New("maximum 16 named accounts")
	}
	seen := map[string]bool{strings.ToLower(c.UUID): true}
	names := map[string]bool{"utama": true}
	for _, a := range c.Accounts {
		if !validAccountName(a.Name) {
			return errors.New("account name must be 1..32 lowercase letters, digits, dash or underscore")
		}
		if names[a.Name] {
			return errors.New("duplicate account name")
		}
		names[a.Name] = true
		if !validUUID(a.UUID) {
			return errors.New("invalid account UUID")
		}
		key := strings.ToLower(a.UUID)
		if seen[key] {
			return errors.New("duplicate account UUID")
		}
		seen[key] = true
	}
	host, port, e := net.SplitHostPort(c.Listen)
	if e != nil || net.ParseIP(host) == nil || net.ParseIP(host).To4() == nil {
		return errors.New("listen must be an IPv4 address and port")
	}
	if _, e = net.LookupPort("udp", port); e != nil {
		return errors.New("invalid listen port")
	}
	altHost, altPort, e := net.SplitHostPort(c.AltListen)
	if e != nil || net.ParseIP(altHost) == nil || net.ParseIP(altHost).To4() == nil {
		return errors.New("altListen must be an IPv4 address and port")
	}
	if _, e = net.LookupPort("udp", altPort); e != nil {
		return errors.New("invalid altListen port")
	}
	if c.Listen == c.AltListen {
		return errors.New("altListen must differ from listen")
	}
	if c.MaxUDP < 1232 || c.MaxUDP > 4096 {
		return errors.New("maxUDP must be 1232..4096")
	}
	if c.Window < 64 || c.Window > 16384 || c.MaxSessions < 1 || c.MaxSessions > 16 || c.MaxStreams < 1 || c.MaxStreams > 256 || c.Workers < 1 || c.Workers > 16 || c.MaxQPS < 100 || c.MaxQPS > 20000 {
		return errors.New("tuning values exceed supported resource bounds")
	}
	return nil
}
func validUUID(s string) bool {
	if len(s) != 36 || s[8] != '-' || s[13] != '-' || s[18] != '-' || s[23] != '-' {
		return false
	}
	b, e := hex.DecodeString(strings.ReplaceAll(s, "-", ""))
	if e != nil || len(b) != 16 {
		return false
	}
	nonzero := false
	for _, v := range b {
		nonzero = nonzero || v != 0
	}
	return nonzero
}
func (c Config) MTU() int {
	if c.MaxUDP >= 3000 {
		return 1200
	}
	if c.MaxUDP >= 2048 {
		return 900
	}
	return 480
}
func (c Config) Summary() string {
	zones := c.Domains
	if len(zones) == 0 {
		zones = []string{c.Domain}
	}
	return fmt.Sprintf("DNS/VLESS server: UDP+TCP DNS (port %s + alias %s), mode2, window=%d, maxUDP=%d, sessions=%d, streams=%d, zones=%d (%s)", c.Listen, c.AltListen, c.Window, c.MaxUDP, c.MaxSessions, c.MaxStreams, len(zones), strings.Join(zones, ", "))
}
