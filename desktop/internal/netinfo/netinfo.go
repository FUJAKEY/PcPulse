// Package netinfo discovers the LAN addresses a phone could use to reach this PC.
package netinfo

import (
	"net"
	"sort"
	"strings"
)

type Kind string

const (
	KindWifi     Kind = "wifi"
	KindEthernet Kind = "ethernet"
	KindVirtual  Kind = "virtual"
	KindVPN      Kind = "vpn"
	KindOther    Kind = "other"
)

type Addr struct {
	Interface string `json:"interface"`
	IP        string `json:"ip"`
	Prefix    int    `json:"prefix"`
	Kind      Kind   `json:"kind"`
	Private   bool   `json:"private"`
	Score     int    `json:"score"`
	MAC       string `json:"mac,omitempty"`
}

var virtualHints = []string{"vethernet", "vmware", "virtualbox", "vbox", "hyper-v", "wsl", "docker", "loopback", "bluetooth", "pseudo", "veth", "br-", "virbr", "vmnet", "podman", "utun", "awdl", "llw"}
var vpnHints = []string{"tailscale", "zerotier", "hamachi", "wireguard", "wg", "tap-", "tap ", "tun", "vpn", "nordlynx", "proton", "radmin", "openvpn", "cloudflare", "warp", "ppp"}
var wifiHints = []string{"wi-fi", "wifi", "wlan", "wireless", "беспровод", "wlp", "wl"}

func classify(name string) Kind {
	l := strings.ToLower(name)
	for _, h := range vpnHints {
		if strings.Contains(l, h) {
			return KindVPN
		}
	}
	for _, h := range virtualHints {
		if strings.Contains(l, h) {
			return KindVirtual
		}
	}
	for _, h := range wifiHints {
		if strings.HasPrefix(l, h) || strings.Contains(l, h) {
			return KindWifi
		}
	}
	if strings.Contains(l, "eth") || strings.Contains(l, "ethernet") || strings.HasPrefix(l, "en") || strings.Contains(l, "lan") || strings.Contains(l, "local area") {
		return KindEthernet
	}
	return KindOther
}

func isPrivate(ip net.IP) bool {
	ip4 := ip.To4()
	if ip4 == nil {
		return false
	}
	switch {
	case ip4[0] == 10:
		return true
	case ip4[0] == 172 && ip4[1] >= 16 && ip4[1] <= 31:
		return true
	case ip4[0] == 192 && ip4[1] == 168:
		return true
	}
	return false
}

func score(a *Addr) int {
	s := 0
	switch a.Kind {
	case KindWifi:
		s += 60
	case KindEthernet:
		s += 55
	case KindOther:
		s += 30
	case KindVPN:
		s += 5
	case KindVirtual:
		s += 0
	}
	if a.Private {
		s += 30
	}
	if strings.HasPrefix(a.IP, "192.168.") {
		s += 8
	}
	if strings.HasSuffix(a.IP, ".1") && a.Kind == KindVirtual {
		s -= 5
	}
	return s
}

// List returns usable IPv4 addresses sorted best-first. Link-local and loopback are skipped.
func List() []Addr {
	ifs, err := net.Interfaces()
	if err != nil {
		return nil
	}
	var out []Addr
	for _, ifc := range ifs {
		if ifc.Flags&net.FlagUp == 0 || ifc.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := ifc.Addrs()
		if err != nil {
			continue
		}
		for _, a := range addrs {
			ipn, ok := a.(*net.IPNet)
			if !ok {
				continue
			}
			ip4 := ipn.IP.To4()
			if ip4 == nil || ip4.IsLoopback() || ip4.IsLinkLocalUnicast() || ip4.IsUnspecified() {
				continue
			}
			ones, _ := ipn.Mask.Size()
			ad := Addr{Interface: ifc.Name, IP: ip4.String(), Prefix: ones, Kind: classify(ifc.Name), Private: isPrivate(ip4), MAC: ifc.HardwareAddr.String()}
			ad.Score = score(&ad)
			out = append(out, ad)
		}
	}
	sort.SliceStable(out, func(i, j int) bool { return out[i].Score > out[j].Score })
	return out
}

// ForQR picks the addresses to publish in the QR code: the preferred adapter (if set and present),
// otherwise the best addresses, de-prioritising virtual adapters. At most max entries.
func ForQR(all []Addr, pref string, max int) []Addr {
	var out []Addr
	if pref != "" {
		for _, a := range all {
			if a.Interface == pref {
				out = append(out, a)
			}
		}
		if len(out) > 0 {
			return out
		}
	}
	for _, a := range all {
		if a.Kind == KindVirtual {
			continue
		}
		out = append(out, a)
		if len(out) >= max {
			return out
		}
	}
	if len(out) == 0 {
		for _, a := range all {
			out = append(out, a)
			if len(out) >= max {
				break
			}
		}
	}
	return out
}
