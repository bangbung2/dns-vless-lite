package server

import (
	"context"
	"crypto/subtle"
	"encoding/hex"
	"errors"
	"github.com/xtaci/smux"
	"io"
	"net"
	"net/netip"
	"strconv"
	"strings"
	"time"
)

var denied = []netip.Prefix{
	netip.MustParsePrefix("0.0.0.0/8"), netip.MustParsePrefix("10.0.0.0/8"), netip.MustParsePrefix("100.64.0.0/10"), netip.MustParsePrefix("127.0.0.0/8"), netip.MustParsePrefix("169.254.0.0/16"), netip.MustParsePrefix("168.63.129.16/32"), netip.MustParsePrefix("172.16.0.0/12"), netip.MustParsePrefix("192.0.0.0/24"), netip.MustParsePrefix("192.0.2.0/24"), netip.MustParsePrefix("192.168.0.0/16"), netip.MustParsePrefix("198.18.0.0/15"), netip.MustParsePrefix("198.51.100.0/24"), netip.MustParsePrefix("203.0.113.0/24"), netip.MustParsePrefix("224.0.0.0/4"), netip.MustParsePrefix("240.0.0.0/4"),
}

func publicIPv4(ip net.IP) bool {
	a, ok := netip.AddrFromSlice(ip)
	if !ok {
		return false
	}
	a = a.Unmap()
	if !a.Is4() || !a.IsGlobalUnicast() {
		return false
	}
	for _, p := range denied {
		if p.Contains(a) {
			return false
		}
	}
	return true
}
func (s *Server) dialPublic(ctx context.Context, network, address string) (net.Conn, error) {
	host, port, e := net.SplitHostPort(address)
	if e != nil {
		return nil, errors.New("target format")
	}
	// Pin the exact validated address used for connection, preventing DNS rebinding.
	ips, e := net.DefaultResolver.LookupIP(ctx, "ip4", host)
	if e != nil {
		return nil, errors.New("target resolution")
	}
	var last error
	for _, ip := range ips {
		if !publicIPv4(ip) {
			continue
		}
		if s.self != nil && s.self.Equal(ip) {
			continue
		}
		conn, e := (&net.Dialer{Timeout: 10 * time.Second}).DialContext(ctx, network, net.JoinHostPort(ip.String(), port))
		if e == nil {
			return conn, nil
		}
		last = e
	}
	if last != nil {
		return nil, errors.New("target connect")
	}
	return nil, errors.New("target policy")
}
func (s *Server) handleStream(stream *smux.Stream, p *peer, authenticate func()) {
	defer stream.Close()
	stream.SetDeadline(time.Now().Add(15 * time.Second))
	var first [1]byte
	if _, e := io.ReadFull(stream, first[:]); e != nil {
		return
	}
	if first[0] == 1 {
		stream.Write([]byte{1})
		return
	}
	if first[0] != 0 {
		s.stats.authFail.Add(1)
		return
	}
	header := make([]byte, 17)
	if _, e := io.ReadFull(stream, header); e != nil {
		return
	}
	authenticated := false
	for _, raw := range s.cfg.AuthUUIDs() {
		expected, e := hex.DecodeString(strings.ReplaceAll(strings.ToLower(raw), "-", ""))
		if e != nil || len(expected) != 16 {
			continue
		}
		if subtle.ConstantTimeCompare(header[:16], expected) == 1 {
			authenticated = true
			break
		}
	}
	if !authenticated {
		s.stats.authFail.Add(1)
		return
	}
	if header[16] > 0 {
		if _, e := io.CopyN(io.Discard, stream, int64(header[16])); e != nil {
			return
		}
	}
	var request [4]byte
	if _, e := io.ReadFull(stream, request[:]); e != nil {
		return
	}
	command := request[0]
	port := int(request[1])<<8 | int(request[2])
	if port == 0 || (command != 1 && command != 2) {
		return
	}
	size := 0
	switch request[3] {
	case 1:
		size = 4
	case 2:
		if _, e := io.ReadFull(stream, first[:]); e != nil {
			return
		}
		size = int(first[0])
		if size == 0 {
			return
		}
	case 3:
		return
	default:
		return
	}
	raw := make([]byte, size)
	if _, e := io.ReadFull(stream, raw); e != nil {
		return
	}
	host := string(raw)
	if request[3] == 1 {
		host = net.IP(raw).String()
	}
	if strings.ContainsAny(host, "\x00\r\n") || len(host) > 253 {
		return
	}
	p.authenticated.Store(true)
	authenticate()
	s.stats.authOK.Add(1)
	ctx, cancel := context.WithTimeout(s.ctx, 12*time.Second)
	defer cancel()
	network := "tcp4"
	if command == 2 {
		network = "udp4"
	}
	remote, e := s.dial(ctx, network, net.JoinHostPort(host, strconv.Itoa(port)))
	if e != nil {
		s.stats.connectFail.Add(1)
		return
	}
	s.connectionsMu.Lock()
	if s.ctx.Err() != nil {
		s.connectionsMu.Unlock()
		remote.Close()
		return
	}
	s.connections[remote] = true
	s.connectionsMu.Unlock()
	defer func() {
		remote.Close()
		s.connectionsMu.Lock()
		delete(s.connections, remote)
		s.connectionsMu.Unlock()
	}()
	if _, e = stream.Write([]byte{0, 0}); e != nil {
		return
	}
	if command == 2 {
		s.stats.udp.Add(1)
		s.proxyUDP(stream, remote)
		return
	}
	s.stats.tcp.Add(1)
	stream.SetDeadline(time.Now().Add(5 * time.Minute))
	remote.SetDeadline(time.Now().Add(5 * time.Minute))
	done := make(chan struct{})
	go func() {
		n, _ := io.Copy(remote, stream)
		s.stats.tx.Add(n)
		if c, ok := remote.(interface{ CloseWrite() error }); ok {
			c.CloseWrite()
		}
		close(done)
	}()
	n, _ := io.Copy(stream, remote)
	s.stats.rx.Add(n)
	remote.Close()
	stream.Close()
	<-done
}
func (s *Server) proxyUDP(stream *smux.Stream, remote net.Conn) {
	stream.SetDeadline(time.Now().Add(60 * time.Second))
	remote.SetDeadline(time.Now().Add(60 * time.Second))
	done := make(chan struct{})
	go func() {
		defer close(done)
		defer remote.Close()
		defer stream.Close()
		for {
			var h [2]byte
			if _, e := io.ReadFull(stream, h[:]); e != nil {
				return
			}
			n := int(h[0])<<8 | int(h[1])
			if n > 60000 {
				return
			}
			b := make([]byte, n)
			if _, e := io.ReadFull(stream, b); e != nil {
				return
			}
			remote.SetDeadline(time.Now().Add(60 * time.Second))
			if _, e := remote.Write(b); e != nil {
				return
			}
			s.stats.udpTX.Add(1)
			s.stats.tx.Add(int64(n))
			stream.SetReadDeadline(time.Now().Add(60 * time.Second))
		}
	}()
	b := make([]byte, 60001)
	for {
		n, e := remote.Read(b)
		if e != nil {
			break
		}
		if n > 60000 {
			continue
		}
		frame := append([]byte{byte(n >> 8), byte(n)}, b[:n]...)
		if _, e = stream.Write(frame); e != nil {
			break
		}
		s.stats.udpRX.Add(1)
		s.stats.rx.Add(int64(n))
		stream.SetDeadline(time.Now().Add(60 * time.Second))
		remote.SetReadDeadline(time.Now().Add(60 * time.Second))
	}
	remote.Close()
	stream.Close()
	<-done
}
