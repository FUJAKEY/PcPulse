package metrics

import (
	"errors"
	"math"
	"strings"
)

// EDID is the decoded subset of a monitor's EDID block that we show to the user.
type EDID struct {
	ManufacturerID string  `json:"manufacturerId"`
	Manufacturer   string  `json:"manufacturer"`
	ProductCode    int     `json:"productCode"`
	Serial         string  `json:"serial,omitempty"`
	Name           string  `json:"name,omitempty"`
	Year           int     `json:"year,omitempty"`
	Week           int     `json:"week,omitempty"`
	Version        string  `json:"version,omitempty"`
	Digital        bool    `json:"digital"`
	BitDepth       int     `json:"bitDepth,omitempty"`
	WidthCm        int     `json:"widthCm,omitempty"`
	HeightCm       int     `json:"heightCm,omitempty"`
	DiagonalIn     float64 `json:"diagonalIn,omitempty"`
	NativeW        int     `json:"nativeW,omitempty"`
	NativeH        int     `json:"nativeH,omitempty"`
	NativeHz       float64 `json:"nativeHz,omitempty"`
	MinHz          int     `json:"minHz,omitempty"`
	MaxHz          int     `json:"maxHz,omitempty"`
	Gamma          float64 `json:"gamma,omitempty"`
	HDR            bool    `json:"hdr,omitempty"`
	Audio          bool    `json:"audio,omitempty"`
}

var vendorNames = map[string]string{
	"DEL": "Dell", "SAM": "Samsung", "GSM": "LG", "LGD": "LG Display", "ACI": "ASUS", "AUS": "ASUS", "AOC": "AOC",
	"BNQ": "BenQ", "HWP": "HP", "HPN": "HP", "LEN": "Lenovo", "PHL": "Philips", "MSI": "MSI", "GBT": "Gigabyte",
	"ACR": "Acer", "VSC": "ViewSonic", "SNY": "Sony", "NEC": "NEC", "EIZ": "EIZO", "IVM": "Iiyama", "CMN": "Chimei Innolux",
	"BOE": "BOE", "AUO": "AU Optronics", "SDC": "Samsung Display", "TSB": "Toshiba", "APP": "Apple", "XMI": "Xiaomi",
	"MAG": "MAG", "KOS": "KOSS", "HKC": "HKC", "HSD": "HannStar", "PAN": "Panasonic", "SHP": "Sharp", "CMO": "Chi Mei",
	"IFS": "InFocus", "OPT": "Optoma", "EPI": "Envision", "KLV": "Konka", "TCL": "TCL", "HIS": "Hisense", "SKY": "Skyworth",
	"DWE": "Daewoo", "ENC": "EIZO", "GWY": "Gateway", "MEI": "Panasonic", "VIZ": "Vizio", "RTK": "Realtek", "HRE": "Haier",
	"MSG": "MSI", "AMW": "Amway", "LNX": "Linux", "MIR": "Mirage", "TMX": "TMX", "ASU": "ASUS", "NVD": "NVIDIA", "TPV": "TPV (Philips/AOC)",
}

// ParseEDID decodes a 128+ byte EDID blob.
func ParseEDID(b []byte) (*EDID, error) {
	if len(b) < 128 {
		return nil, errors.New("edid too short")
	}
	hdr := []byte{0, 255, 255, 255, 255, 255, 255, 0}
	for i, v := range hdr {
		if b[i] != v {
			return nil, errors.New("bad edid header")
		}
	}
	e := &EDID{}
	m := uint16(b[8])<<8 | uint16(b[9])
	e.ManufacturerID = string([]byte{byte((m>>10)&0x1F) + 64, byte((m>>5)&0x1F) + 64, byte(m&0x1F) + 64})
	e.Manufacturer = vendorNames[e.ManufacturerID]
	if e.Manufacturer == "" {
		e.Manufacturer = e.ManufacturerID
	}
	e.ProductCode = int(b[10]) | int(b[11])<<8
	if sn := uint32(b[12]) | uint32(b[13])<<8 | uint32(b[14])<<16 | uint32(b[15])<<24; sn != 0 && sn != 0x01010101 {
		e.Serial = itoa(int(sn))
	}
	e.Week = int(b[16])
	e.Year = int(b[17]) + 1990
	e.Version = itoa(int(b[18])) + "." + itoa(int(b[19]))
	e.Digital = b[20]&0x80 != 0
	if e.Digital {
		switch (b[20] >> 4) & 7 {
		case 1:
			e.BitDepth = 6
		case 2:
			e.BitDepth = 8
		case 3:
			e.BitDepth = 10
		case 4:
			e.BitDepth = 12
		case 5:
			e.BitDepth = 14
		case 6:
			e.BitDepth = 16
		}
	}
	e.WidthCm, e.HeightCm = int(b[21]), int(b[22])
	if b[23] != 0xFF {
		e.Gamma = math.Round((float64(b[23])+100)/100*100) / 100
	}

	// 4 descriptor blocks of 18 bytes at offsets 54, 72, 90, 108
	var wMM, hMM int
	for i := 0; i < 4; i++ {
		d := b[54+18*i : 54+18*(i+1)]
		pclk := int(d[0]) | int(d[1])<<8
		if pclk != 0 {
			if e.NativeW != 0 {
				continue // first detailed timing is the preferred/native one
			}
			ha := int(d[2]) | (int(d[4])&0xF0)<<4
			hb := int(d[3]) | (int(d[4])&0x0F)<<8
			va := int(d[5]) | (int(d[7])&0xF0)<<4
			vb := int(d[6]) | (int(d[7])&0x0F)<<8
			e.NativeW, e.NativeH = ha, va
			if tot := (ha + hb) * (va + vb); tot > 0 {
				e.NativeHz = math.Round(float64(pclk)*10000/float64(tot)*100) / 100
			}
			wMM = int(d[12]) | (int(d[14])&0xF0)<<4
			hMM = int(d[13]) | (int(d[14])&0x0F)<<8
			continue
		}
		switch d[3] {
		case 0xFC:
			e.Name = descText(d[5:])
		case 0xFF:
			if s := descText(d[5:]); s != "" {
				e.Serial = s
			}
		case 0xFD:
			e.MinHz, e.MaxHz = int(d[5]), int(d[6])
		}
	}
	if wMM > 0 && hMM > 0 {
		e.DiagonalIn = math.Round(math.Hypot(float64(wMM), float64(hMM))/25.4*10) / 10
	} else if e.WidthCm > 0 && e.HeightCm > 0 {
		e.DiagonalIn = math.Round(math.Hypot(float64(e.WidthCm), float64(e.HeightCm))/2.54*10) / 10
	}

	// extension blocks: CTA-861 data blocks (HDR static metadata / audio)
	ext := int(b[126])
	for n := 1; n <= ext && len(b) >= 128*(n+1); n++ {
		blk := b[128*n : 128*(n+1)]
		if blk[0] != 0x02 {
			continue
		}
		dtd := int(blk[2])
		if dtd < 4 || dtd > 127 {
			continue
		}
		for p := 4; p < dtd; {
			tag, ln := blk[p]>>5, int(blk[p]&0x1F)
			if p+1+ln > 128 {
				break
			}
			if tag == 1 {
				e.Audio = true
			}
			if tag == 7 && ln >= 2 && blk[p+1] == 0x06 { // extended tag: HDR static metadata
				e.HDR = true
			}
			p += 1 + ln
		}
	}
	return e, nil
}

func descText(b []byte) string {
	var sb strings.Builder
	for _, c := range b[:13] {
		if c == 0x0A || c == 0 {
			break
		}
		sb.WriteByte(c)
	}
	return strings.TrimSpace(sb.String())
}

func itoa(v int) string {
	if v == 0 {
		return "0"
	}
	neg := v < 0
	if neg {
		v = -v
	}
	var buf [20]byte
	i := len(buf)
	for v > 0 {
		i--
		buf[i] = byte('0' + v%10)
		v /= 10
	}
	if neg {
		i--
		buf[i] = '-'
	}
	return string(buf[i:])
}
