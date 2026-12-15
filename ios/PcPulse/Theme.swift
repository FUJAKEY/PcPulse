import SwiftUI

extension Color {
    /// 0xAARRGGBB
    init(argb: UInt32) {
        let a = Double((argb >> 24) & 255) / 255
        let r = Double((argb >> 16) & 255) / 255
        let g = Double((argb >> 8) & 255) / 255
        let b = Double(argb & 255) / 255
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

struct Palette {
    let id: String
    let dark: Bool
    let bg: Color, bg2: Color, a1: Color, a2: Color
    var text = Color(argb: 0xFFEEF1FF)
    var muted = Color(argb: 0xFF9AA3C7)
    var faint = Color(argb: 0xFF6B7499)
    var card = Color(argb: 0x0EFFFFFF)
    var cardHi = Color(argb: 0x16FFFFFF)
    var stroke = Color(argb: 0x1AFFFFFF)
    var track = Color(argb: 0x14FFFFFF)
    var ok = Color(argb: 0xFF34D399)
    var warn = Color(argb: 0xFFFBBF24)
    var bad = Color(argb: 0xFFFB7185)

    var accent: LinearGradient { LinearGradient(colors: [a1, a2], startPoint: .topLeading, endPoint: .bottomTrailing) }
    var background: LinearGradient { LinearGradient(colors: [bg, bg2], startPoint: .top, endPoint: .bottom) }
    var scheme: ColorScheme { dark ? .dark : .light }

    func load(_ pct: Double) -> Color { pct >= 90 ? bad : (pct >= 70 ? warn : a1) }
    func temp(_ c: Double?) -> Color {
        guard let c = c else { return muted }
        return c >= 85 ? bad : (c >= 70 ? warn : ok)
    }
}

enum Palettes {
    static let aurora = Palette(id: "aurora", dark: true, bg: Color(argb: 0xFF0A0E1F), bg2: Color(argb: 0xFF11173A), a1: Color(argb: 0xFF7C5CFF), a2: Color(argb: 0xFF22D3EE))
    static let midnight = Palette(id: "midnight", dark: true, bg: Color(argb: 0xFF070B16), bg2: Color(argb: 0xFF0D1630), a1: Color(argb: 0xFF4F8CFF), a2: Color(argb: 0xFF8AB4FF))
    static let cyber = Palette(id: "cyber", dark: true, bg: Color(argb: 0xFF0B0614), bg2: Color(argb: 0xFF1A0A2E), a1: Color(argb: 0xFFFF2E97), a2: Color(argb: 0xFF00F0FF))
    static let emerald = Palette(id: "emerald", dark: true, bg: Color(argb: 0xFF06110F), bg2: Color(argb: 0xFF0A2620), a1: Color(argb: 0xFF10E0A0), a2: Color(argb: 0xFFB6FF6B))
    static let sunset = Palette(id: "sunset", dark: true, bg: Color(argb: 0xFF150B12), bg2: Color(argb: 0xFF2A1020), a1: Color(argb: 0xFFFF7A45), a2: Color(argb: 0xFFFF3D81))
    static let ocean = Palette(id: "ocean", dark: true, bg: Color(argb: 0xFF041420), bg2: Color(argb: 0xFF06304A), a1: Color(argb: 0xFF00B4FF), a2: Color(argb: 0xFF00FFD0))
    static let amoled: Palette = {
        var p = Palette(id: "amoled", dark: true, bg: Color(argb: 0xFF000000), bg2: Color(argb: 0xFF06060C), a1: Color(argb: 0xFF8B9CFF), a2: Color(argb: 0xFF5EEAD4))
        p.card = Color(argb: 0x0BFFFFFF)
        return p
    }()
    static let light: Palette = {
        var p = Palette(id: "light", dark: false, bg: Color(argb: 0xFFEEF1FB), bg2: Color(argb: 0xFFE0E6FB), a1: Color(argb: 0xFF5B5BF5), a2: Color(argb: 0xFF06B6D4))
        p.text = Color(argb: 0xFF161B3A); p.muted = Color(argb: 0xFF566090); p.faint = Color(argb: 0xFF8A93BB)
        p.card = Color(argb: 0xB8FFFFFF); p.cardHi = Color(argb: 0xF2FFFFFF); p.stroke = Color(argb: 0x1A1E285A); p.track = Color(argb: 0x171E285A)
        p.ok = Color(argb: 0xFF059669); p.warn = Color(argb: 0xFFD97706); p.bad = Color(argb: 0xFFE11D48)
        return p
    }()
    static let all: [Palette] = [aurora, midnight, cyber, emerald, sunset, ocean, amoled, light]
    static func byId(_ id: String) -> Palette { all.first { $0.id == id } ?? aurora }
}
