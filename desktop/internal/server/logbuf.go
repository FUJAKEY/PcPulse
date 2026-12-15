package server

import (
	"strings"
	"sync"
)

// LogBuffer keeps the last N log lines for the diagnostics page.
type LogBuffer struct {
	mu    sync.Mutex
	lines []string
	part  string
	Max   int
}

func NewLogBuffer(max int) *LogBuffer { return &LogBuffer{Max: max} }

func (b *LogBuffer) Write(p []byte) (int, error) {
	b.mu.Lock()
	defer b.mu.Unlock()
	data := b.part + string(p)
	parts := strings.Split(data, "\n")
	b.part = parts[len(parts)-1]
	for _, l := range parts[:len(parts)-1] {
		if l = strings.TrimRight(l, "\r"); l != "" {
			b.lines = append(b.lines, l)
		}
	}
	if len(b.lines) > b.Max {
		b.lines = b.lines[len(b.lines)-b.Max:]
	}
	return len(p), nil
}

func (b *LogBuffer) Lines() []string {
	b.mu.Lock()
	defer b.mu.Unlock()
	return append([]string(nil), b.lines...)
}
