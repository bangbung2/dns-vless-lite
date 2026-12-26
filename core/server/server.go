package server

import (
	"context"
	"dnsvlesslite/dns"
	"dnsvlesslite/turbotunnel"
	"encoding/binary"
	kcp "github.com/xtaci/kcp-go/v5"
	"github.com/xtaci/smux"
	"io"
	"net"
	"sync"
	"sync/atomic"
	"time"
)

type counters struct{ queries, answers, limited, authOK, authFail, tcp, udp, udpTX, udpRX, tx, rx, connectFail atomic.Int64 }
type dnsJob struct {
	data []byte
	addr net.Addr
	sock *net.UDPConn
}
type Server struct {
	cfg                                 Config
	zone, nameserver                    dns.Name
	zones                               []dns.Name
	udp                                 *net.UDPConn
	udpAlt                              *net.UDPConn
	tcp                                 net.Listener
	tcpAlt                              net.Listener
	self                                net.IP
	hub                                 *packetHub
	listener                            *kcp.Listener
	ctx                                 context.Context
	cancel                              context.CancelFunc
	shutdown                            sync.Once
	wg                                  sync.WaitGroup
	jobs                                chan dnsJob
	rate                                atomic.Int64
	stats                               counters
	sessionSlots, streamSlots, tcpSlots chan struct{}
	sessionsMu                          sync.Mutex
	sessions                            map[*smux.Session]bool
	connectionsMu                       sync.Mutex
	connections                         map[net.Conn]bool
	dial                                func(context.Context, string, string) (net.Conn, error)
}

func New(c Config) (*Server, error) {
	c.Defaults()
	if e := c.Validate(); e != nil {
		return nil, e
	}
	addr, e := net.ResolveUDPAddr("udp4", c.Listen)
	if e != nil {
		return nil, e
	}
	udp, e := net.ListenUDP("udp4", addr)
	if e != nil {
		return nil, e
	}
	udp.SetReadBuffer(1024 * 1024)
	udp.SetWriteBuffer(1024 * 1024)
	tcp, e := net.Listen("tcp4", udp.LocalAddr().String())
	if e != nil {
		udp.Close()
		return nil, e
	}
	altAddr, e := net.ResolveUDPAddr("udp4", c.AltListen)
	if e != nil {
		tcp.Close()
		udp.Close()
		return nil, e
	}
	udpAlt, e := net.ListenUDP("udp4", altAddr)
	if e != nil {
		tcp.Close()
		udp.Close()
		return nil, e
	}
	udpAlt.SetReadBuffer(1024 * 1024)
	udpAlt.SetWriteBuffer(1024 * 1024)
	tcpAlt, e := net.Listen("tcp4", udpAlt.LocalAddr().String())
	if e != nil {
		udpAlt.Close()
		tcp.Close()
		udp.Close()
		return nil, e
	}
	hub := newHub()
	listener, e := kcp.ServeConn(nil, 0, 0, hub)
	if e != nil {
		tcpAlt.Close()
		udpAlt.Close()
		tcp.Close()
		udp.Close()
		return nil, e
	}
	ctx, cancel := context.WithCancel(context.Background())
	zone, _ := dns.ParseName(c.Domain)
	ns, _ := dns.ParseName(c.Nameserver)
	zones := make([]dns.Name, 0, len(c.Domains))
	for _, d := range c.Domains {
		if z, e := dns.ParseName(d); e == nil {
			zones = append(zones, z)
		}
	}
	if len(zones) == 0 {
		zones = append(zones, zone)
	}
	s := &Server{cfg: c, zone: zone, zones: zones, nameserver: ns, udp: udp, udpAlt: udpAlt, tcp: tcp, tcpAlt: tcpAlt, self: addr.IP, hub: hub, listener: listener, ctx: ctx, cancel: cancel, jobs: make(chan dnsJob, 16384), sessionSlots: make(chan struct{}, c.MaxSessions), streamSlots: make(chan struct{}, c.MaxStreams), tcpSlots: make(chan struct{}, 8), sessions: make(map[*smux.Session]bool), connections: make(map[net.Conn]bool)}
	s.dial = s.dialPublic
	return s, nil
}
func (s *Server) Addr() string { return s.udp.LocalAddr().String() }

// matchZone returns the served zone that n belongs to, preferring the longest
// match so that a zone nested under another still works.
func (s *Server) matchZone(n dns.Name) (dns.Name, bool) {
	var best dns.Name
	for _, z := range s.zones {
		if _, ok := n.TrimSuffix(z); !ok {
			continue
		}
		if len(z) > len(best) {
			best = z
		}
	}
	if best == nil {
		return nil, false
	}
	return best, true
}
func (s *Server) AltAddr() string {
	if s.udpAlt != nil {
		return s.udpAlt.LocalAddr().String()
	}
	return ""
}
func (s *Server) Snapshot() map[string]int64 {
	return map[string]int64{"dnsQueries": s.stats.queries.Load(), "dnsAnswers": s.stats.answers.Load(), "rateLimited": s.stats.limited.Load(), "queueDrops": s.hub.drops.Load(), "authenticatedStreams": s.stats.authOK.Load(), "authFailed": s.stats.authFail.Load(), "tcpStreams": s.stats.tcp.Load(), "udpStreams": s.stats.udp.Load(), "udpTX": s.stats.udpTX.Load(), "udpRX": s.stats.udpRX.Load(), "txBytes": s.stats.tx.Load(), "rxBytes": s.stats.rx.Load(), "connectFailed": s.stats.connectFail.Load()}
}
func (s *Server) Close() {
	s.shutdown.Do(func() {
		s.cancel()
		s.udp.Close()
		s.udpAlt.Close()
		s.tcp.Close()
		s.tcpAlt.Close()
		s.listener.Close()
		s.hub.Close()
		s.sessionsMu.Lock()
		for session := range s.sessions {
			session.Close()
		}
		s.sessionsMu.Unlock()
		s.connectionsMu.Lock()
		for c := range s.connections {
			c.Close()
		}
		s.connectionsMu.Unlock()
	})
}
func (s *Server) Run(ctx context.Context) error {
	go func() {
		select {
		case <-ctx.Done():
			s.Close()
		case <-s.ctx.Done():
		}
	}()
	s.wg.Add(4 + s.cfg.Workers + 2)
	go func() { defer s.wg.Done(); s.readUDP(s.udp) }()
	go func() { defer s.wg.Done(); s.readUDP(s.udpAlt) }()
	go func() { defer s.wg.Done(); s.acceptTCP(s.tcp) }()
	go func() { defer s.wg.Done(); s.acceptTCP(s.tcpAlt) }()
	go func() { defer s.wg.Done(); s.acceptKCP() }()
	go func() {
		defer s.wg.Done()
		ticker := time.NewTicker(time.Second)
		defer ticker.Stop()
		for {
			select {
			case <-s.ctx.Done():
				return
			case <-ticker.C:
				s.rate.Store(0)
			}
		}
	}()
	for i := 0; i < s.cfg.Workers; i++ {
		go func() {
			defer s.wg.Done()
			for {
				select {
				case <-s.ctx.Done():
					return
				case job := <-s.jobs:
					if b := s.response(job.data, false); b != nil {
						if _, e := job.sock.WriteTo(b, job.addr); e == nil {
							s.stats.answers.Add(1)
						}
					}
				}
			}
		}()
	}
	<-s.ctx.Done()
	s.Close()
	s.wg.Wait()
	return nil
}
func (s *Server) allowQuery() bool {
	s.stats.queries.Add(1)
	if s.rate.Add(1) > int64(s.cfg.MaxQPS) {
		s.stats.limited.Add(1)
		return false
	}
	return true
}
func (s *Server) readUDP(sock *net.UDPConn) {
	b := make([]byte, 4097)
	for {
		n, addr, e := sock.ReadFrom(b)
		if e != nil {
			return
		}
		if n > 4096 || !s.allowQuery() {
			continue
		}
		job := dnsJob{append([]byte(nil), b[:n]...), addr, sock}
		select {
		case s.jobs <- job:
		case <-s.ctx.Done():
			return
		default:
			s.hub.drops.Add(1)
		}
	}
}
func (s *Server) acceptTCP(l net.Listener) {
	for {
		conn, e := l.Accept()
		if e != nil {
			return
		}
		select {
		case s.tcpSlots <- struct{}{}:
		default:
			conn.Close()
			continue
		}
		s.connectionsMu.Lock()
		if s.ctx.Err() != nil {
			s.connectionsMu.Unlock()
			conn.Close()
			<-s.tcpSlots
			return
		}
		s.connections[conn] = true
		s.connectionsMu.Unlock()
		s.wg.Add(1)
		go func() {
			defer s.wg.Done()
			defer func() {
				conn.Close()
				<-s.tcpSlots
				s.connectionsMu.Lock()
				delete(s.connections, conn)
				s.connectionsMu.Unlock()
			}()
			for {
				conn.SetDeadline(time.Now().Add(15 * time.Second))
				var h [2]byte
				if _, e := io.ReadFull(conn, h[:]); e != nil {
					return
				}
				n := int(binary.BigEndian.Uint16(h[:]))
				if n < 12 || n > 4096 {
					return
				}
				b := make([]byte, n)
				if _, e := io.ReadFull(conn, b); e != nil || !s.allowQuery() {
					return
				}
				answer := s.response(b, true)
				if len(answer) == 0 {
					return
				}
				frame := append([]byte{byte(len(answer) >> 8), byte(len(answer))}, answer...)
				if _, e := conn.Write(frame); e != nil {
					return
				}
				s.stats.answers.Add(1)
			}
		}()
	}
}
func (s *Server) acceptKCP() {
	for {
		conn, e := s.listener.AcceptKCP()
		if e != nil {
			return
		}
		select {
		case s.sessionSlots <- struct{}{}:
		default:
			conn.Close()
			continue
		}
		conn.SetStreamMode(true)
		conn.SetNoDelay(1, 10, 2, 1)
		conn.SetWindowSize(s.cfg.Window, s.cfg.Window)
		conn.SetACKNoDelay(true)
		if !conn.SetMtu(s.cfg.MTU()) {
			conn.Close()
			<-s.sessionSlots
			continue
		}
		cfg := smux.DefaultConfig()
		cfg.Version = 2
		cfg.KeepAliveInterval = 10 * time.Second
		cfg.KeepAliveTimeout = 90 * time.Second
		cfg.MaxReceiveBuffer = 8 * 1024 * 1024
		cfg.MaxStreamBuffer = 1024 * 1024
		session, e := smux.Server(conn, cfg)
		if e != nil {
			conn.Close()
			<-s.sessionSlots
			continue
		}
		s.sessionsMu.Lock()
		if s.ctx.Err() != nil {
			s.sessionsMu.Unlock()
			session.Close()
			conn.Close()
			<-s.sessionSlots
			return
		}
		s.sessions[session] = true
		s.sessionsMu.Unlock()
		id, ok := conn.RemoteAddr().(turbotunnel.ClientID)
		if !ok {
			session.Close()
			conn.Close()
			<-s.sessionSlots
			continue
		}
		p := s.hub.get(id, false)
		if p == nil {
			session.Close()
			conn.Close()
			<-s.sessionSlots
			continue
		}
		s.wg.Add(1)
		go func() {
			defer s.wg.Done()
			defer func() {
				session.Close()
				conn.Close()
				<-s.sessionSlots
				s.sessionsMu.Lock()
				delete(s.sessions, session)
				s.sessionsMu.Unlock()
			}()
			authenticated := make(chan struct{})
			var once sync.Once
			authenticate := func() { once.Do(func() { close(authenticated) }) }
			go func() {
				timer := time.NewTimer(20 * time.Second)
				defer timer.Stop()
				select {
				case <-authenticated:
				case <-timer.C:
					session.Close()
				case <-s.ctx.Done():
				}
			}()
			for {
				stream, e := session.AcceptStream()
				if e != nil {
					return
				}
				select {
				case s.streamSlots <- struct{}{}:
				default:
					stream.Close()
					continue
				}
				s.wg.Add(1)
				go func() { defer s.wg.Done(); defer func() { <-s.streamSlots }(); s.handleStream(stream, p, authenticate) }()
			}
		}()
	}
}
