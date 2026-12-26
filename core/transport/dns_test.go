package transport

import (
	"bytes"
	"dnsvlesslite/dns"
	"testing"
)

// wireOf builds a response message, serializes it, and returns the bytes a
// client would actually receive.
func wireOf(t *testing.T, q uint16, data []byte, zone dns.Name) (*dns.Message, []byte) {
	t.Helper()
	m := dns.Message{ID: 0x1234, Flags: 0x8180, Answer: []dns.RR{{Name: zone, Type: q, Class: 1, TTL: 0, Data: data}}}
	b, err := m.WireFormat()
	if err != nil {
		t.Fatalf("wire format %d: %v", q, err)
	}
	parsed, err := dns.MessageFromWireFormat(b)
	if err != nil {
		t.Fatalf("re-parse %d: %v", q, err)
	}
	return &parsed, b
}

// TestEveryCarrierRoundTrips proves that every record type the table says can
// carry payload survives its own encoder: encode, serialize to wire, parse,
// decode. A type that fails here would break silently in production, so the
// table's carrier claims are tested rather than trusted.
func TestEveryCarrierRoundTrips(t *testing.T) {
	zone, _ := dns.ParseName("tunnel.example.invalid")
	// Two length-prefixed packets, deliberately including bytes that are
	// invalid as text so raw carriers cannot cheat.
	payload := []byte{0, 4, 0xff, 0x00, 0x81, 0x7f, 0, 3, 0xc0, 0x01, 0xfe}

	for _, qt := range dns.QTypes {
		if qt.Class == dns.CarrierNone {
			continue
		}
		if qt.Class == dns.CarrierName {
			// Fit inside the smaller name-carrier ceiling.
			limit := dns.NameCarrierMaxPayload(dns.ZoneWireLen(zone))
			if limit < len(payload) {
				t.Skipf("zone too long for name carrier: %d < %d", limit, len(payload))
			}
		}
		data := dns.EncodeCarrier(qt.Code, payload, zone)
		if data == nil {
			t.Fatalf("%s: carrier claims support but rejected a %d-byte payload", qt.Name, len(payload))
		}
		resp, raw := wireOf(t, qt.Code, data, zone)
		got := dnsResponsePayload(resp, zone, qt.Code, raw)
		if !bytes.Equal(got, payload) {
			t.Fatalf("%s (%d, %s): round-trip mismatch: got %d bytes, want %d",
				qt.Name, qt.Code, qt.Class, len(got), len(payload))
		}
	}
}

// TestCarriersSurviveNameCompression is the regression test for the single
// riskiest part of this design: a resolver may rewrite the RDATA name suffix
// into a compression pointer. The decoder must still recover the payload.
func TestCarriersSurviveNameCompression(t *testing.T) {
	zone, _ := dns.ParseName("t.example")
	payload := []byte{0, 2, 0xaa, 0xbb}
	data := dns.EncodeCarrier(2 /* NS */, payload, zone)
	if data == nil {
		t.Fatal("NS carrier refused a 4-byte payload")
	}

	// Build a message where the answer name is compressed against the question
	// name, exactly as a resolver would emit it.
	q := dns.Question{Name: zone, Type: 2, Class: 1}
	m := dns.Message{ID: 7, Flags: 0x8180, Question: []dns.Question{q}, Answer: []dns.RR{{Name: zone, Type: 2, Class: 1, Data: data}}}
	raw, err := m.WireFormat()
	if err != nil {
		t.Fatal(err)
	}
	// Sanity: the writer already used a pointer somewhere in this message.
	if !bytes.Contains(raw, []byte{0xc0}) {
		t.Skip("message builder produced no compression pointer; nothing to test")
	}
	parsed, err := dns.MessageFromWireFormat(raw)
	if err != nil {
		t.Fatalf("parse: %v", err)
	}
	if got := dnsResponsePayload(&parsed, zone, 2, raw); !bytes.Equal(got, payload) {
		t.Fatalf("compressed name carrier lost payload: got %x want %x", got, payload)
	}
}

// TestFallbackTXTStillReadable keeps mixed versions working: a server that does
// not know the requested type answers TXT, and the client must accept it.
func TestFallbackTXTStillReadable(t *testing.T) {
	zone, _ := dns.ParseName("tunnel.example.invalid")
	payload := []byte{0, 2, 0x01, 0x02}
	data := dns.EncodeCarrier(16, payload, zone)
	resp, raw := wireOf(t, 16, data, zone)
	if got := dnsResponsePayload(resp, zone, 15 /* we asked MX */, raw); !bytes.Equal(got, payload) {
		t.Fatalf("TXT fallback not read: got %x", got)
	}
}

// TestRejectsForeignAndMalformed makes sure a real DNSKEY or CAA record that
// happens to share the answer slot is not mistaken for tunnel data.
func TestRejectsForeignAndMalformed(t *testing.T) {
	zone, _ := dns.ParseName("tunnel.example.invalid")
	cases := []struct {
		name string
		q    uint16
		data []byte
	}{
		{"dnskeysig without our prefix", 48, []byte{0x01, 0x01, 0x03, 0x08, 0xde, 0xad}},
		{"caa without our tag", 257, []byte{0, 4, 'i', 's', 's', 'x', 'a', 'b'}},
		{"shorthanded raw", 48, []byte{1, 0}},
		{"non-carrier A", 1, []byte{1, 2, 3, 4}},
		{"unknown type", 65000, []byte{1, 2, 3}},
		{"empty", 16, nil},
	}
	for _, c := range cases {
		resp, raw := wireOf(t, c.q, c.data, zone)
		if got := dnsResponsePayload(resp, zone, c.q, raw); got != nil {
			t.Fatalf("%s: accepted %x", c.name, got)
		}
	}
}

// TestNameCarrierCeiling documents the cost of name-carried payload: a 4-label
// name holds far less than a TXT RDATA of the same budget.
func TestNameCarrierCeiling(t *testing.T) {
	zone, _ := dns.ParseName("tunnel.example.invalid")
	limit := dns.NameCarrierMaxPayload(dns.ZoneWireLen(zone))
	if limit <= 0 || limit >= 200 {
		t.Fatalf("unexpected name carrier ceiling: %d", limit)
	}
	tooBig := bytes.Repeat([]byte{0xab}, limit+1)
	if dns.EncodeCarrier(2, tooBig, zone) != nil {
		t.Fatal("name carrier accepted more than its ceiling")
	}
	if dns.EncodeCarrier(2, tooBig[:limit], zone) == nil {
		t.Fatal("name carrier rejected its own ceiling")
	}
}
