import Foundation

enum Fmt {
    static func pct(_ v: Double, _ digits: Int = 0) -> String { String(format: "%.\(digits)f%%", v) }

    static func mhz(_ v: Double?) -> String {
        guard let v = v, v > 0 else { return "—" }
        return v >= 1000 ? String(format: "%.2f GHz", v / 1000) : String(format: "%.0f MHz", v)
    }

    static func temp(_ c: Double?, fahrenheit: Bool) -> String {
        guard let c = c else { return "—" }
        return fahrenheit ? String(format: "%.0f°F", c * 9 / 5 + 32) : String(format: "%.0f°C", c)
    }

    static func mb(_ v: Double) -> String {
        v >= 1024 ? String(format: "%.1f GB", v / 1024) : String(format: "%.0f MB", v)
    }

    static func gb(_ v: Double) -> String {
        v >= 1024 ? String(format: "%.2f TB", v / 1024) : String(format: "%.0f GB", v)
    }

    static func kbs(_ v: Double) -> String {
        v >= 1024 ? String(format: "%.1f MB/s", v / 1024) : String(format: "%.0f KB/s", v)
    }

    static func mbs(_ v: Double) -> String {
        v >= 1 ? String(format: "%.1f MB/s", v) : String(format: "%.0f KB/s", v * 1024)
    }

    static func watts(_ v: Double?) -> String { v == nil ? "—" : String(format: "%.0f W", v!) }
    static func rpm(_ v: Double?) -> String { v == nil ? "—" : String(format: "%.0f RPM", v!) }

    static func uptime(_ sec: Int64) -> String {
        let d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60
        if d > 0 { return "\(d)d \(h)h \(m)m" }
        if h > 0 { return "\(h)h \(m)m" }
        return "\(m)m"
    }

    static func date(_ ms: Int64) -> String {
        if ms <= 0 { return "—" }
        let f = DateFormatter()
        f.dateStyle = .short; f.timeStyle = .medium
        return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000))
    }

    static func cache(_ kb: Double?) -> String {
        guard let kb = kb, kb > 0 else { return "—" }
        return kb >= 1024 ? String(format: "%.0f MB", kb / 1024) : String(format: "%.0f KB", kb)
    }
}
