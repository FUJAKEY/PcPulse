package server

import (
	"encoding/json"
	"sync"
)

// Hub is a tiny pub/sub used to push events to the desktop UI (SSE) streams.
type Hub struct {
	mu   sync.Mutex
	subs map[chan []byte]struct{}
}

func NewHub() *Hub { return &Hub{subs: map[chan []byte]struct{}{}} }

func (h *Hub) Subscribe() (chan []byte, func()) {
	ch := make(chan []byte, 64)
	h.mu.Lock()
	h.subs[ch] = struct{}{}
	h.mu.Unlock()
	return ch, func() {
		h.mu.Lock()
		delete(h.subs, ch)
		h.mu.Unlock()
	}
}

func (h *Hub) Publish(event string, v any) {
	b, err := json.Marshal(map[string]any{"event": event, "data": v})
	if err != nil {
		return
	}
	h.mu.Lock()
	for ch := range h.subs {
		select {
		case ch <- b:
		default: // slow consumer: drop
		}
	}
	h.mu.Unlock()
}

func (h *Hub) Count() int { h.mu.Lock(); defer h.mu.Unlock(); return len(h.subs) }
