package server

import (
	"crypto/rand"
	"fmt"
	"math/big"
	"strings"
	"sync"
	"time"
)

// Pairing manages the short-lived one-time code embedded in the QR.
type Pairing struct {
	mu       sync.Mutex
	code     string
	manual   string
	expires  time.Time
	lifetime func() time.Duration
	bad      int
	locked   bool // an approval is pending for the current code
	onChange func()
}

const codeAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

func randString(n int, alphabet string) string {
	var sb strings.Builder
	for i := 0; i < n; i++ {
		v, _ := rand.Int(rand.Reader, big.NewInt(int64(len(alphabet))))
		sb.WriteByte(alphabet[v.Int64()])
	}
	return sb.String()
}

func NewPairing(lifetime func() time.Duration, onChange func()) *Pairing {
	p := &Pairing{lifetime: lifetime, onChange: onChange}
	p.rotateLocked()
	return p
}

func (p *Pairing) rotateLocked() {
	p.code = randString(20, codeAlphabet)
	m := randString(8, "0123456789")
	p.manual = m[:4] + "-" + m[4:]
	p.expires = time.Now().Add(p.lifetime())
	p.bad = 0
	p.locked = false
}

// Current returns the active code, the human-friendly code and its expiry. It rotates when expired.
func (p *Pairing) Current() (code, manual string, expires time.Time) {
	p.mu.Lock()
	changed := false
	if time.Now().After(p.expires) && !p.locked {
		p.rotateLocked()
		changed = true
	}
	code, manual, expires = p.code, p.manual, p.expires
	p.mu.Unlock()
	if changed && p.onChange != nil {
		p.onChange()
	}
	return
}

func (p *Pairing) Refresh() {
	p.mu.Lock()
	p.rotateLocked()
	p.mu.Unlock()
	if p.onChange != nil {
		p.onChange()
	}
}

type PairResult int

const (
	PairOK PairResult = iota
	PairInvalid
	PairExpired
	PairBusy
)

// Begin validates a presented code (QR code or the manual one). On success the code is locked until Finish.
func (p *Pairing) Begin(presented string) PairResult {
	presented = strings.ToUpper(strings.ReplaceAll(strings.TrimSpace(presented), " ", ""))
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.locked {
		return PairBusy
	}
	manualNorm := strings.ReplaceAll(p.manual, "-", "")
	if presented == "" || (presented != p.code && presented != manualNorm && presented != p.manual) {
		p.bad++
		if p.bad >= 5 { // anti brute-force: burn the code
			p.rotateLocked()
			go func() {
				if p.onChange != nil {
					p.onChange()
				}
			}()
		}
		return PairInvalid
	}
	if time.Now().After(p.expires) {
		return PairExpired
	}
	p.locked = true
	return PairOK
}

// Finish consumes the code after the pairing attempt ended (success or denial) and issues a new one.
func (p *Pairing) Finish() {
	p.mu.Lock()
	p.rotateLocked()
	p.mu.Unlock()
	if p.onChange != nil {
		p.onChange()
	}
}

// Approvals tracks pending "allow this device?" prompts shown on the PC.
type Approvals struct {
	mu      sync.Mutex
	pending map[string]chan bool
	info    map[string]map[string]any
}

func NewApprovals() *Approvals {
	return &Approvals{pending: map[string]chan bool{}, info: map[string]map[string]any{}}
}

func (a *Approvals) Add(id string, info map[string]any) chan bool {
	ch := make(chan bool, 1)
	a.mu.Lock()
	a.pending[id] = ch
	info["id"] = id
	a.info[id] = info
	a.mu.Unlock()
	return ch
}

// List returns the approvals waiting for a decision (so a UI opened later can still show them).
func (a *Approvals) List() []map[string]any {
	a.mu.Lock()
	defer a.mu.Unlock()
	out := []map[string]any{}
	for _, v := range a.info {
		out = append(out, v)
	}
	return out
}

func (a *Approvals) Remove(id string) {
	a.mu.Lock()
	delete(a.pending, id)
	delete(a.info, id)
	a.mu.Unlock()
}

func (a *Approvals) Resolve(id string, allow bool) bool {
	a.mu.Lock()
	ch, ok := a.pending[id]
	a.mu.Unlock()
	if ok {
		select {
		case ch <- allow:
		default:
		}
	}
	return ok
}

func (r PairResult) String() string { return fmt.Sprintf("pair(%d)", int(r)) }
