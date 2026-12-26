package server

import (
	"bytes"
	"context"
	"crypto/tls"
	"dnsvlesslite/dns"
	"dnsvlesslite/engine"
	"dnsvlesslite/turbotunnel"
	"encoding/base32"
	"encoding/binary"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

func fixtureConfig() Config {
	// AltListen must not fall back to the real 0.0.0.0:5300 default: the test
	// packages run in parallel, so two fixtures would fight over that port.
	// It still has to differ from Listen, so take a real ephemeral port.
	return Config{Listen: "127.0.0.1:0", AltListen: freeUDPAddr(), Domain: "tunnel.example.invalid", Nameserver: "ns1.example.invalid", UUID: "11111111-1111-1111-1111-111111111111"}
}

// freeUDPAddr reserves and releases an ephemeral UDP port so the fixture gets a
// concrete address that is not the shared 5300 default.
func freeUDPAddr() string {
	c, err := net.ListenPacket("udp4", "127.0.0.1:0")
	if err != nil {
		return "127.0.0.1:0"
	}
	addr := c.LocalAddr().String()
	c.Close()
	return addr
}

func runFixture(t *testing.T, s *Server) {
	t.Helper()
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan error, 1)
	go func() { done <- s.Run(ctx) }()
	t.Cleanup(func() {
		cancel()
		s.Close()
		select {
		case e := <-done:
			if e != nil {
				t.Error(e)
			}
		case <-time.After(5 * time.Second):
			t.Error("server did not stop")
		}
	})
}
func TestRealServerClientTLSAndUDP(t *testing.T) {
	body := strings.Repeat("independent-real-server-", 2048)
	target := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Length", stringInt(len(body)))
		io.WriteString(w, body)
	}))
	defer target.Close()
	echo, e := net.ListenPacket("udp4", "127.0.0.1:0")
	if e != nil {
		t.Fatal(e)
	}
	defer echo.Close()
	go func() {
		b := make([]byte, 65535)
		for {
			n, addr, e := echo.ReadFrom(b)
			if e != nil {
				return
			}
			echo.WriteTo(b[:n], addr)
		}
	}()
	for _, maxUDP := range []int{1232, 4096} {
		for _, kind := range []string{"SPF", "URI", "CAA", "DNSKEY", "NULL", "TXT"} {
			t.Run(kind+"-"+stringInt(maxUDP), func(t *testing.T) {
				cfg := fixtureConfig()
				cfg.MaxUDP = maxUDP
				s, e := New(cfg)
				if e != nil {
					t.Fatal(e)
				}
				s.dial = func(ctx context.Context, network, address string) (net.Conn, error) {
					dest := strings.TrimPrefix(target.URL, "https://")
					if network == "udp4" {
						dest = echo.LocalAddr().String()
					}
					return (&net.Dialer{}).DialContext(ctx, network, dest)
				}
				runFixture(t, s)
				tun, e := engine.New(engine.Config{UUID: s.cfg.UUID, Domain: s.cfg.Domain, Resolver: s.Addr(), QType: kind, SmuxVersion: 2, Performance: true})
				if e != nil {
					t.Fatal(e)
				}
				defer tun.Close()
				if e = tun.VerifySession(); e != nil {
					t.Fatal("control handshake", e)
				}
				conn, e := tun.Open("example.invalid", 443, 1)
				if e != nil {
					t.Fatal(e)
				}
				defer conn.Close()
				conn.SetDeadline(time.Now().Add(15 * time.Second))
				config := target.Client().Transport.(*http.Transport).TLSClientConfig.Clone()
				config.ServerName = "example.com"
				secure := tls.Client(conn, config)
				if e = secure.Handshake(); e != nil {
					t.Fatal("verified TLS", e)
				}
				io.WriteString(secure, "GET / HTTP/1.1\r\nHost: example.invalid\r\nConnection: close\r\n\r\n")
				all, e := io.ReadAll(secure)
				if e != nil || !bytes.Contains(all, []byte(body)) {
					t.Fatal("HTTP payload", len(all), e)
				}
				secure.Close()
				udp, e := tun.Open("example.invalid", 9000, 2)
				if e != nil {
					t.Fatal(e)
				}
				defer udp.Close()
				udp.SetDeadline(time.Now().Add(10 * time.Second))
				for _, n := range []int{0, 1, 31, 1200, 4096} {
					data := bytes.Repeat([]byte{0x5a}, n)
					udp.Write(append([]byte{byte(n >> 8), byte(n)}, data...))
					var h [2]byte
					if _, e = io.ReadFull(udp, h[:]); e != nil {
						t.Fatal("UDP header", e)
					}
					got := make([]byte, int(binary.BigEndian.Uint16(h[:])))
					if _, e = io.ReadFull(udp, got); e != nil || !bytes.Equal(got, data) {
						t.Fatal("UDP boundaries", n, e)
					}
				}
				if s.Snapshot()["authenticatedStreams"] < 2 {
					t.Fatal("missing authentication")
				}
			})
		}
	}
}
func stringInt(v int) string {
	if v == 0 {
		return "0"
	}
	var b [20]byte
	i := len(b)
	for v > 0 {
		i--
		b[i] = byte('0' + v%10)
		v /= 10
	}
	return string(b[i:])
}
func TestWrongUUIDNeverDials(t *testing.T) {
	s, e := New(fixtureConfig())
	if e != nil {
		t.Fatal(e)
	}
	var calls atomic.Int64
	s.dial = func(context.Context, string, string) (net.Conn, error) { calls.Add(1); return nil, net.ErrClosed }
	runFixture(t, s)
	tun, e := engine.New(engine.Config{UUID: "22222222-2222-2222-2222-222222222222", Domain: s.cfg.Domain, Resolver: s.Addr(), QType: "SPF", SmuxVersion: 2})
	if e != nil {
		t.Fatal(e)
	}
	defer tun.Close()
	if e = tun.VerifySession(); e != nil {
		t.Fatal(e)
	}
	conn, e := tun.Open("example.invalid", 443, 1)
	if e != nil {
		t.Fatal(e)
	}
	defer conn.Close()
	conn.SetDeadline(time.Now().Add(3 * time.Second))
	var b [1]byte
	if _, e = conn.Read(b[:]); e == nil {
		t.Fatal("invalid account accepted")
	}
	if calls.Load() != 0 || s.Snapshot()["authFailed"] != 1 {
		t.Fatal("auth bypass")
	}
}
func TestNamedAccountSessionAccepted(t *testing.T) {
	cfg := fixtureConfig()
	cfg.Defaults()
	cfg.Accounts = []Account{{Name: "tamu-1", UUID: "33333333-3333-4333-8333-333333333333"}}
	if e := cfg.Validate(); e != nil {
		t.Fatal(e)
	}
	s, e := New(cfg)
	if e != nil {
		t.Fatal(e)
	}
	remote := make(chan net.Conn, 1)
	s.dial = func(context.Context, string, string) (net.Conn, error) {
		a, b := net.Pipe()
		remote <- b
		return a, nil
	}
	runFixture(t, s)
	tun, e := engine.New(engine.Config{UUID: cfg.Accounts[0].UUID, Domain: s.cfg.Domain, Resolver: s.Addr(), QType: "SPF", SmuxVersion: 2})
	if e != nil {
		t.Fatal(e)
	}
	defer tun.Close()
	if e = tun.VerifySession(); e != nil {
		t.Fatal("named account rejected", e)
	}
	conn, e := tun.Open("example.invalid", 443, 1)
	if e != nil {
		t.Fatal(e)
	}
	defer conn.Close()
	select {
	case b := <-remote:
		defer b.Close()
	case <-time.After(3 * time.Second):
		t.Fatal("named account did not open outbound stream")
	}
	if s.Snapshot()["authenticatedStreams"] < 1 {
		t.Fatal("named account missing from auth counters")
	}
}

func TestAccountValidation(t *testing.T) {
	good := fixtureConfig()
	good.Defaults()
	good.Accounts = []Account{{Name: "tamu_1", UUID: "33333333-3333-4333-8333-333333333333"}}
	if e := good.Validate(); e != nil {
		t.Fatal(e)
	}
	bad := func(mutate func(*Config)) {
		c := good
		mutate(&c)
		if c.Validate() == nil {
			t.Fatal("invalid account accepted")
		}
	}
	bad(func(c *Config) { c.Accounts[0].Name = "-bad" })
	bad(func(c *Config) { c.Accounts[0].UUID = "bad" })
	bad(func(c *Config) { c.Accounts[0].UUID = c.UUID })
	bad(func(c *Config) {
		c.Accounts = append(c.Accounts, Account{Name: "tamu_1", UUID: "44444444-4444-4444-8444-444444444444"})
	})
}

func TestDestinationPolicy(t *testing.T) {
	for _, ip := range []string{"127.0.0.1", "10.0.0.1", "100.100.100.200", "169.254.169.254", "168.63.129.16", "172.16.1.2", "192.168.1.1", "192.0.2.2", "198.18.0.1", "203.0.113.2", "224.0.0.1", "255.255.255.255", "::1", "::ffff:127.0.0.1", "2001:4860:4860::8888"} {
		if publicIPv4(net.ParseIP(ip)) {
			t.Fatal("allowed private/reserved target", ip)
		}
	}
	for _, ip := range []string{"1.1.1.1", "8.8.8.8"} {
		if !publicIPv4(net.ParseIP(ip)) {
			t.Fatal("blocked public target")
		}
	}
}
func TestDNSAuthorityTCPAndTruncation(t *testing.T) {
	c := fixtureConfig()
	c.MaxUDP = 4096
	s, e := New(c)
	if e != nil {
		t.Fatal(e)
	}
	runFixture(t, s)
	apex, _ := dns.ParseName(c.Domain)
	nsquery := dns.Message{ID: 42, Question: []dns.Question{{Name: apex, Type: 2, Class: 1}}}
	wire, _ := nsquery.WireFormat()
	conn, e := net.Dial("tcp", s.Addr())
	if e != nil {
		t.Fatal(e)
	}
	defer conn.Close()
	conn.SetDeadline(time.Now().Add(3 * time.Second))
	conn.Write(append([]byte{byte(len(wire) >> 8), byte(len(wire))}, wire...))
	var h [2]byte
	io.ReadFull(conn, h[:])
	b := make([]byte, int(binary.BigEndian.Uint16(h[:])))
	if _, e = io.ReadFull(conn, b); e != nil {
		t.Fatal(e)
	}
	r, e := dns.MessageFromWireFormat(b)
	if e != nil || r.ID != 42 || len(r.Answer) != 1 || r.Answer[0].Type != 2 || r.Flags&0x400 == 0 {
		t.Fatal("authoritative NS")
	}
	id := turbotunnel.ClientID{1, 2, 3, 4, 5, 6, 7, 8}
	p := s.hub.get(id, true)
	p.authenticated.Store(true)
	packet := bytes.Repeat([]byte{0x5a}, 900)
	p.outgoing <- packet
	// An empty poll with a valid client ID and random-padding prefix.
	encoded := strings.ToLower(b32.EncodeToString(append(id[:], 224)))
	name, _ := dns.ParseName(encoded + "." + c.Domain)
	q := dns.Message{ID: 99, Question: []dns.Question{{Name: name, Type: 257, Class: 1}}, Additional: []dns.RR{{Type: 41, Class: 512}}}
	wire, _ = q.WireFormat()
	r, e = dns.MessageFromWireFormat(s.response(wire, false))
	if e != nil || r.Flags&0x200 == 0 || !bytes.Equal(p.stash, packet) {
		t.Fatal("truncation/stash")
	}
	r, e = dns.MessageFromWireFormat(s.response(wire, true))
	if e != nil || r.Flags&0x200 != 0 || len(r.Answer) != 1 || p.stash != nil {
		t.Fatal("TCP fallback")
	}
	outside, _ := dns.ParseName("outside.invalid")
	q.Question[0].Name = outside
	wire, _ = q.WireFormat()
	r, _ = dns.MessageFromWireFormat(s.response(wire, false))
	if r.Flags&15 != 5 {
		t.Fatal("not authoritative outside zone")
	}
}
func TestConfigBounds(t *testing.T) {
	good := fixtureConfig()
	good.Defaults()
	if e := good.Validate(); e != nil {
		t.Fatal(e)
	}
	for _, mutate := range []func(*Config){func(c *Config) { c.UUID = "invalid" }, func(c *Config) { c.UUID = "00000000-0000-0000-0000-000000000000" }, func(c *Config) { c.MaxUDP = 8192 }, func(c *Config) { c.Window = 32768 }, func(c *Config) { c.Nameserver = "ns." + c.Domain }, func(c *Config) { c.Listen = "localhost:53" }} {
		c := good
		mutate(&c)
		if c.Validate() == nil {
			t.Fatal("invalid config accepted")
		}
	}
}

func TestStopCancelsIdleOutbound(t *testing.T) {
	s, e := New(fixtureConfig())
	if e != nil {
		t.Fatal(e)
	}
	remote := make(chan net.Conn, 1)
	s.dial = func(context.Context, string, string) (net.Conn, error) {
		a, b := net.Pipe()
		remote <- b
		return a, nil
	}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	done := make(chan error, 1)
	go func() { done <- s.Run(ctx) }()
	defer s.Close()
	tun, e := engine.New(engine.Config{UUID: s.cfg.UUID, Domain: s.cfg.Domain, Resolver: s.Addr(), QType: "SPF", SmuxVersion: 2})
	if e != nil {
		t.Fatal(e)
	}
	defer tun.Close()
	if e = tun.VerifySession(); e != nil {
		t.Fatal(e)
	}
	conn, e := tun.Open("example.invalid", 443, 1)
	if e != nil {
		t.Fatal(e)
	}
	defer conn.Close()
	select {
	case b := <-remote:
		defer b.Close()
	case <-time.After(3 * time.Second):
		t.Fatal("no outbound connection")
	}
	s.Close()
	select {
	case <-done:
	case <-time.After(2 * time.Second):
		t.Fatal("idle outbound prevented shutdown")
	}
}

// carrierQuery builds a syntactically valid upstream query name for the given
// record type, so response() reaches the carrier-selection code instead of
// bouncing on NXDOMAIN.
func carrierQuery(t *testing.T, zone dns.Name, qtype uint16) []byte {
	t.Helper()
	pkt := make([]byte, 24)
	pkt[4] = 81 // KCP cmdPush, the only command upstream() accepts
	decoded := append(bytes.Repeat([]byte{0x11}, 8), byte(len(pkt)))
	decoded = append(decoded, pkt...)
	enc := base32.StdEncoding.WithPadding(base32.NoPadding).EncodeToString(decoded)
	labels := make([]string, 0, len(zone)+1)
	labels = append(labels, strings.ToLower(enc))
	for _, l := range zone {
		labels = append(labels, string(l))
	}
	name, err := dns.ParseName(strings.Join(labels, "."))
	if err != nil {
		t.Fatalf("query name: %v", err)
	}
	m := dns.Message{ID: 0x4242, Flags: 0x0100, Question: []dns.Question{{Name: name, Type: qtype, Class: 1}}}
	wire, err := m.WireFormat()
	if err != nil {
		t.Fatalf("query wire: %v", err)
	}
	return wire
}

// TestServerAnswersInRequestedCarrier is the end-to-end proof that the server
// honours a requested record type instead of answering everything with TXT.
func TestServerAnswersInRequestedCarrier(t *testing.T) {
	s, err := New(fixtureConfig())
	if err != nil {
		t.Fatal(err)
	}
	runFixture(t, s)
	zone, _ := dns.ParseName(fixtureConfig().Domain)

	for _, qt := range dns.QTypes {
		if qt.Class == dns.CarrierNone {
			continue
		}
		reply := s.response(carrierQuery(t, zone, qt.Code), false)
		if reply == nil {
			t.Fatalf("%s: no response", qt.Name)
		}
		m, err := dns.MessageFromWireFormat(reply)
		if err != nil {
			t.Fatalf("%s: bad response: %v", qt.Name, err)
		}
		if len(m.Answer) != 1 {
			t.Fatalf("%s: %d answers, want 1", qt.Name, len(m.Answer))
		}
		if m.Answer[0].Type != qt.Code {
			t.Fatalf("%s: answered as type %d, not %d", qt.Name, m.Answer[0].Type, qt.Code)
		}
	}
}

// TestServerFallsBackToTXTForNonCarriers keeps the documented fallback: a valid
// query type that cannot frame a packet stream is answered as TXT, which every
// client in the field can read.
func TestServerFallsBackToTXTForNonCarriers(t *testing.T) {
	s, err := New(fixtureConfig())
	if err != nil {
		t.Fatal(err)
	}
	runFixture(t, s)
	zone, _ := dns.ParseName(fixtureConfig().Domain)
	for _, code := range []uint16{1, 28, 255, 252} { // A, AAAA, ANY, AXFR
		m, err := dns.MessageFromWireFormat(s.response(carrierQuery(t, zone, code), false))
		if err != nil || len(m.Answer) != 1 {
			t.Fatalf("type %d: unusable response", code)
		}
		if m.Answer[0].Type != 16 {
			t.Fatalf("type %d answered as %d, want TXT fallback", code, m.Answer[0].Type)
		}
	}
}

// TestServerServesMultipleDomains proves one process can serve several
// delegated zones, which is what lets a single VPS answer for more than one
// tunnel domain.
func TestServerServesMultipleDomains(t *testing.T) {
	cfg := fixtureConfig()
	cfg.Domains = []string{cfg.Domain, "second.example.invalid", "deep.third.example.invalid"}
	s, err := New(cfg)
	if err != nil {
		t.Fatal(err)
	}
	runFixture(t, s)

	for _, d := range cfg.Domains {
		zone, err := dns.ParseName(d)
		if err != nil {
			t.Fatal(err)
		}
		// Payload query: must be answered in the requested carrier type.
		m, err := dns.MessageFromWireFormat(s.response(carrierQuery(t, zone, 15), false))
		if err != nil || len(m.Answer) != 1 {
			t.Fatalf("%s: unusable response", d)
		}
		if m.Answer[0].Type != 15 {
			t.Fatalf("%s: answered type %d, want MX 15", d, m.Answer[0].Type)
		}
		// Apex NS: each zone must name itself, not the primary zone.
		q := dns.Message{ID: 9, Flags: 0x0100, Question: []dns.Question{{Name: zone, Type: 2, Class: 1}}}
		wire, _ := q.WireFormat()
		m, err = dns.MessageFromWireFormat(s.response(wire, false))
		if err != nil || len(m.Answer) != 1 {
			t.Fatalf("%s: no apex NS answer", d)
		}
		if got := m.Answer[0].Name.String(); got != d {
			t.Fatalf("%s: apex NS owner is %q", d, got)
		}
	}

	// A zone we do not serve must be refused, not answered from the primary.
	outside, _ := dns.ParseName("nope.example.invalid")
	q := dns.Message{ID: 10, Flags: 0x0100, Question: []dns.Question{{Name: outside, Type: 16, Class: 1}}}
	wire, _ := q.WireFormat()
	m, err := dns.MessageFromWireFormat(s.response(wire, false))
	if err != nil {
		t.Fatal(err)
	}
	if m.Rcode() != 5 {
		t.Fatalf("unserved zone answered with rcode %d, want REFUSED 5", m.Rcode())
	}
}

// TestConfigMultipleDomainsValidation covers the config side of multi-zone.
func TestConfigMultipleDomainsValidation(t *testing.T) {
	base := fixtureConfig()
	base.Domains = []string{"a.example.invalid", "A.example.invalid.", "b.example.invalid"}
	c := base
	c.Defaults()
	if err := c.Validate(); err != nil {
		t.Fatalf("valid multi-zone config rejected: %v", err)
	}
	// Primary zone stays first, the extra zones follow, and a duplicate that
	// differs only by case or a trailing dot collapses into one entry.
	want := []string{base.Domain, "a.example.invalid", "b.example.invalid"}
	if len(c.Domains) != len(want) {
		t.Fatalf("zones = %v, want %v", c.Domains, want)
	}
	for i := range want {
		if c.Domains[i] != want[i] {
			t.Fatalf("zones = %v, want %v", c.Domains, want)
		}
	}
	if c.Domain != c.Domains[0] {
		t.Fatalf("primary domain %q is not the first zone %q", c.Domain, c.Domains[0])
	}

	bad := fixtureConfig()
	bad.Nameserver = "ns.second.example.invalid"
	bad.Domains = []string{"first.example.invalid", "second.example.invalid"}
	if err := bad.Validate(); err == nil {
		t.Fatal("nameserver inside one of the zones must be rejected")
	}

	tooMany := fixtureConfig()
	for i := 0; i < 9; i++ {
		tooMany.Domains = append(tooMany.Domains, "z"+string(rune('a'+i))+".example.invalid")
	}
	if err := tooMany.Validate(); err == nil {
		t.Fatal("more than 8 domains must be rejected")
	}
}
