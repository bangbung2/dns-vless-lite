// Package engine is an experimental, unverified interoperability candidate.
// No compatibility with the user's existing server is claimed.
package engine

import (
	"dnsvlesslite/dns"
	"dnsvlesslite/transport"
	"encoding/hex"
	"errors"
	kcp "github.com/xtaci/kcp-go/v5"
	"github.com/xtaci/smux"
	"io"
	"net"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

type Config struct {
	UUID        string `json:"uuid"`
	Domain      string `json:"domain"`
	Resolver    string `json:"resolver"`
	QType       string `json:"qtype"`
	SmuxVersion int    `json:"smuxVersion"`
	Performance bool   `json:"performance"`
	Listen      string `json:"listen"`
	Password    string `json:"password"`
	StatsFile   string `json:"statsFile"`
}
type Tunnel struct {
	session   *smux.Session
	kcp       *kcp.UDPSession
	packets   *transport.DNSPacketConn
	udp       net.PacketConn
	once      sync.Once
	uuid      []byte
	responses atomic.Int64
	confirmed atomic.Bool
	closed    chan struct{}
}

func New(c Config) (*Tunnel, error) {
	id, err := hex.DecodeString(strings.ReplaceAll(c.UUID, "-", ""))
	if err != nil || len(id) != 16 {
		return nil, errors.New("invalid account ID")
	}
	var q uint16
	switch strings.ToUpper(c.QType) {
	case "NULL":
		q = 10
	case "TXT":
		q = 16
	case "SPF":
		q = 99
	case "URI":
		q = 256
	case "CAA":
		q = 257
	case "DNSKEY":
		q = 48
	default:
		return nil, errors.New("this core currently supports SPF, URI, CAA, DNSKEY, NULL and TXT")
	}
	zone, err := dns.ParseName(c.Domain)
	if err != nil {
		return nil, errors.New("invalid DNS zone")
	}
	remote, err := net.ResolveUDPAddr("udp", c.Resolver)
	if err != nil {
		return nil, errors.New("resolver address invalid")
	}
	if remote.Port < 1 {
		return nil, errors.New("resolver port invalid")
	}
	udp, err := net.ListenPacket("udp", "0.0.0.0:0")
	if err != nil {
		return nil, err
	}
	if socket, ok := udp.(*net.UDPConn); ok && c.Performance {
		socket.SetReadBuffer(1024 * 1024)
		socket.SetWriteBuffer(256 * 1024)
	}
	// The Android host routes this UDP connection through a protected loopback relay.
	pc := transport.NewDNSPacketConn(udp, remote, zone, q)
	capacity := 254
	for _, label := range zone {
		capacity -= len(label) + 1
	}
	mtu := (capacity*63/64)*5/8 - 8 - 1 - 3 - 1
	if mtu < 80 {
		pc.Close()
		udp.Close()
		return nil, errors.New("DNS zone too long")
	}
	conn, err := kcp.NewConn2(remote, nil, 0, 0, pc)
	if err != nil {
		pc.Close()
		udp.Close()
		return nil, err
	}
	conn.SetStreamMode(true)
	conn.SetNoDelay(0, 20, 0, 1)
  window := 256
  if c.Performance {
   window = 16384
  }
  conn.SetWindowSize(window, window)
	conn.SetACKNoDelay(true)
	conn.SetMtu(mtu)
	cfg := smux.DefaultConfig()
	cfg.Version = c.SmuxVersion
	if cfg.Version == 0 {
		cfg.Version = 2
	}
	cfg.KeepAliveInterval = 10 * time.Second
	cfg.KeepAliveTimeout = 90 * time.Second
	cfg.MaxReceiveBuffer = 2 * 1024 * 1024
	cfg.MaxStreamBuffer = 256 * 1024
	if c.Performance {
		cfg.MaxReceiveBuffer = 8 * 1024 * 1024
		cfg.MaxStreamBuffer = 1024 * 1024
	}
	sess, err := smux.Client(conn, cfg)
	if err != nil {
		conn.Close()
		pc.Close()
		udp.Close()
		return nil, err
	}
	return &Tunnel{session: sess, kcp: conn, packets: pc, udp: udp, uuid: id, closed: make(chan struct{})}, nil
}
func (t *Tunnel) Close() {
	t.once.Do(func() { close(t.closed); t.session.Close(); t.kcp.Close(); t.packets.Close(); t.udp.Close() })
}
func (t *Tunnel) Stats() map[string]int64 {
	s := t.packets.Stats()
	s["vlessResponses"] = t.responses.Load()
	if t.confirmed.Load() {
		s["sessionConfirmed"] = 1
	} else {
		s["sessionConfirmed"] = 0
	}
	return s
}
func (t *Tunnel) Open(host string, port int, command byte) (net.Conn, error) {
	if port < 1 || port > 65535 {
		return nil, errors.New("invalid target port")
	}
	stream, err := t.session.OpenStream()
	if err != nil {
		return nil, err
	}
	header := append([]byte{0}, t.uuid...)
	header = append(header, 0, command, byte(port>>8), byte(port))
	ip := net.ParseIP(host)
	if ip != nil && ip.To4() != nil {
		header = append(header, 1)
		header = append(header, ip.To4()...)
	} else if ip != nil {
		header = append(header, 3)
		header = append(header, ip.To16()...)
	} else {
		if len(host) == 0 || len(host) > 253 {
			stream.Close()
			return nil, errors.New("invalid target host")
		}
		header = append(header, 2, byte(len(host)))
		header = append(header, host...)
	}
	stream.SetWriteDeadline(time.Now().Add(20 * time.Second))
	if _, err = stream.Write(header); err != nil {
		stream.Close()
		return nil, err
	}
	stream.SetWriteDeadline(time.Time{})
	return &vlessConn{Conn: stream, onResponse: func() { t.responses.Add(1) }}, nil
}

type vlessConn struct {
	net.Conn
	prefix     sync.Once
	prefixErr  error
	onResponse func()
}

func (c *vlessConn) Read(b []byte) (int, error) {
	c.prefix.Do(func() {
		h := make([]byte, 2)
		_, c.prefixErr = io.ReadFull(c.Conn, h)
		if c.prefixErr == io.EOF {
			c.prefixErr = io.ErrUnexpectedEOF
		}
		if c.prefixErr != nil {
			return
		}
		if h[0] != 0 {
			c.prefixErr = errors.New("unexpected VLESS response version")
			return
		}
		if h[1] > 0 {
			_, c.prefixErr = io.CopyN(io.Discard, c.Conn, int64(h[1]))
			if c.prefixErr == io.EOF {
				c.prefixErr = io.ErrUnexpectedEOF
			}
		}
		if c.prefixErr == nil && c.onResponse != nil {
			c.onResponse()
		}
	})
	if c.prefixErr != nil {
		return 0, c.prefixErr
	}
	return c.Conn.Read(b)
}

// Preserve TCP half-close: app upload EOF must not discard a pending response.
func (c *vlessConn) CloseWrite() error {
	if stream, ok := c.Conn.(interface{ CloseWrite() error }); ok {
		return stream.CloseWrite()
	}
	return c.Conn.Close()
}
