//go:build !windows

package system

import (
	"bytes"
	"image"
	"image/color"
	"image/jpeg"
)

// Development stubs so the agent runs (headless) on Linux/macOS.

func Power(action string, delaySec int) error {
	switch action {
	case "lock", "sleep", "hibernate", "shutdown", "restart", "logoff", "cancel", "screen_off":
		return nil // pretend success in dev mode
	}
	return ErrUnsupported
}

func MediaKey(key string, repeat int) error { return nil }
func Run(command string) error              { return ErrUnsupported }

var devClipboard string

func SetClipboard(text string) error { devClipboard = text; return nil }
func GetClipboard() (string, error)  { return devClipboard, nil }

func Screenshot(rect *image.Rectangle, maxWidth, quality int) ([]byte, int, int, error) {
	w, h := 960, 540
	img := image.NewRGBA(image.Rect(0, 0, w, h))
	for y := 0; y < h; y++ {
		for x := 0; x < w; x++ {
			img.Set(x, y, color.RGBA{uint8(40 + x*80/w), uint8(30 + y*100/h), 160, 255})
		}
	}
	var b bytes.Buffer
	if err := jpeg.Encode(&b, img, &jpeg.Options{Quality: 70}); err != nil {
		return nil, 0, 0, err
	}
	return b.Bytes(), w, h, nil
}

func KeepAwake(on bool) {}
