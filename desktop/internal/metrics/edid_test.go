package metrics

import "testing"

func TestParseEDID(t *testing.T) {
	raw := SampleEDID("DEL", "DELL U2723QE", 2023, 14, 60, 27, 3840, 2160, 60)
	e, err := ParseEDID(raw)
	if err != nil {
		t.Fatal(err)
	}
	if e.ManufacturerID != "DEL" || e.Manufacturer != "Dell" {
		t.Errorf("vendor %q %q", e.ManufacturerID, e.Manufacturer)
	}
	if e.Name != "DELL U2723QE" {
		t.Errorf("name %q", e.Name)
	}
	if e.NativeW != 3840 || e.NativeH != 2160 {
		t.Errorf("native %dx%d", e.NativeW, e.NativeH)
	}
	if e.NativeHz < 59.5 || e.NativeHz > 60.5 {
		t.Errorf("hz %v", e.NativeHz)
	}
	if e.Year != 2023 || e.Week != 14 {
		t.Errorf("date %d/%d", e.Week, e.Year)
	}
	if e.DiagonalIn < 26 || e.DiagonalIn > 28 {
		t.Errorf("diag %v", e.DiagonalIn)
	}
	if e.BitDepth != 10 || !e.Digital || !e.HDR || !e.Audio {
		t.Errorf("flags %+v", e)
	}
	if e.MaxHz != 60 {
		t.Errorf("maxhz %d", e.MaxHz)
	}
	if _, err := ParseEDID(raw[:50]); err == nil {
		t.Error("expected error for short edid")
	}
}
