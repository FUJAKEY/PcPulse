package metrics

// SampleEDID builds a synthetic but valid EDID block (used by the simulator and tests).
func SampleEDID(vendor, name string, year, week, hz, diagIn, w, h, refresh int) []byte {
	b := make([]byte, 256)
	copy(b, []byte{0, 255, 255, 255, 255, 255, 255, 0})
	m := uint16(vendor[0]-64)<<10 | uint16(vendor[1]-64)<<5 | uint16(vendor[2]-64)
	b[8], b[9] = byte(m>>8), byte(m)
	b[10], b[11] = 0xB1, 0xA0
	b[12], b[13], b[14], b[15] = 0x78, 0x56, 0x34, 0x12
	b[16], b[17] = byte(week), byte(year-1990)
	b[18], b[19] = 1, 4
	b[20] = 0xB5 // digital, 10 bit
	// physical size for a 16:9 panel with the given diagonal
	wmm := float64(diagIn) * 25.4 * 16 / 18.357
	hmm := wmm * 9 / 16
	b[21], b[22] = byte(wmm/10), byte(hmm/10)
	b[23] = 120 // gamma 2.2
	// preferred timing: approximate blanking (CVT-RB like: h 160, v 62)
	hb, vb := 160, 62
	pclk := (w + hb) * (h + vb) * refresh / 10000
	d := b[54:72]
	d[0], d[1] = byte(pclk), byte(pclk>>8)
	d[2], d[3], d[4] = byte(w), byte(hb), byte((w>>4)&0xF0)|byte((hb>>8)&0x0F)
	d[5], d[6], d[7] = byte(h), byte(vb), byte((h>>4)&0xF0)|byte((vb>>8)&0x0F)
	wm, hm := int(wmm), int(hmm)
	d[12], d[13], d[14] = byte(wm), byte(hm), byte((wm>>4)&0xF0)|byte((hm>>8)&0x0F)
	// name descriptor
	n := b[72:90]
	n[3] = 0xFC
	text := []byte(name + "\n")
	for i := 5; i < 18; i++ {
		if i-5 < len(text) {
			n[i] = text[i-5]
		} else {
			n[i] = 0x20
		}
	}
	// range limits
	r := b[90:108]
	r[3], r[5], r[6] = 0xFD, 48, byte(refresh)
	b[126] = 1
	// CTA extension with HDR static metadata + audio block
	e := b[128:256]
	e[0], e[1], e[2] = 0x02, 3, 4+2+4
	e[4] = 1<<5 | 1 // audio block, len 1
	e[5] = 0
	e[6] = 7<<5 | 3 // extended tag block, len 3
	e[7], e[8], e[9] = 0x06, 0x03, 0x01
	return b
}
