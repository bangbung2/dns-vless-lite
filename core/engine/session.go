package engine

import (
	"errors"
	"io"
	"time"
)

// VerifySession performs the DNSTT server's control-stream exchange before any
// VLESS stream is opened. This is transport setup, not VLESS authentication.
// Implemented independently from the observed one-byte wire exchange; no
// reference-app executable or implementation is incorporated.
func (t *Tunnel) VerifySession() error {
	stream, err := t.session.OpenStream()
	if err != nil {
		return err
	}
	defer stream.Close()
	stream.SetDeadline(time.Now().Add(8 * time.Second))
	if _, err = stream.Write([]byte{1}); err != nil {
		return err
	}
	var reply [1]byte
	if _, err = io.ReadFull(stream, reply[:]); err != nil {
		return err
	}
	if reply[0] != 1 {
		return errors.New("DNSTT control response rejected")
	}
	t.confirmed.Store(true)
	return nil
}
