package system

import (
	"image"
	"runtime"
)

func lockThread()   { runtime.LockOSThread() }
func unlockThread() { runtime.UnlockOSThread() }

// ScaleDown shrinks img so that its width is at most maxWidth using box averaging. maxWidth <= 0 keeps the size.
func ScaleDown(img *image.RGBA, maxWidth int) *image.RGBA {
	w, h := img.Rect.Dx(), img.Rect.Dy()
	if maxWidth <= 0 || w <= maxWidth {
		return img
	}
	nw := maxWidth
	nh := h * nw / w
	if nh < 1 {
		nh = 1
	}
	out := image.NewRGBA(image.Rect(0, 0, nw, nh))
	for y := 0; y < nh; y++ {
		sy0, sy1 := y*h/nh, (y+1)*h/nh
		if sy1 <= sy0 {
			sy1 = sy0 + 1
		}
		for x := 0; x < nw; x++ {
			sx0, sx1 := x*w/nw, (x+1)*w/nw
			if sx1 <= sx0 {
				sx1 = sx0 + 1
			}
			var r, g, b, n uint32
			// sample at most 4x4 points per output pixel for speed
			stepY, stepX := (sy1-sy0+3)/4, (sx1-sx0+3)/4
			if stepY < 1 {
				stepY = 1
			}
			if stepX < 1 {
				stepX = 1
			}
			for sy := sy0; sy < sy1; sy += stepY {
				row := sy * img.Stride
				for sx := sx0; sx < sx1; sx += stepX {
					i := row + sx*4
					r += uint32(img.Pix[i])
					g += uint32(img.Pix[i+1])
					b += uint32(img.Pix[i+2])
					n++
				}
			}
			o := y*out.Stride + x*4
			out.Pix[o], out.Pix[o+1], out.Pix[o+2], out.Pix[o+3] = uint8(r/n), uint8(g/n), uint8(b/n), 255
		}
	}
	return out
}
