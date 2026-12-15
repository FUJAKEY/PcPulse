import SwiftUI

struct HardwareView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @State private var loading = false

    var body: some View {
        Page(title: app.t("hw.title"), subtitle: session.hw?.os.host) {
            ConnBanner(session: session)
            if let h = session.hw {
                cpu(h.cpu)
                if !h.gpus.isEmpty { gpus(h.gpus) }
                ram(h.ram)
                if !h.disks.isEmpty { disks(h.disks) }
                if !h.monitors.isEmpty { monitors(h.monitors) }
                system(h)
            } else {
                HStack { Spacer(); ProgressView().tint(app.p.a1); Spacer() }.padding(.top, 40)
            }
            GhostButton(title: app.t("hw.refreshBtn"), icon: "arrow.clockwise", enabled: !loading) {
                loading = true
                Task { await session.reloadHardware(); loading = false }
            }
        }
    }

    private func row(_ label: String, _ value: String?) -> some View {
        Group { if let v = value, !v.isEmpty { StatRow(label: label, value: v) } }
    }

    private func cpu(_ c: HwCpu) -> some View {
        Card {
            CardTitle(icon: "cpu", title: app.t("hw.cpu"))
            Text(c.name ?? "—").font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
            row(app.t("hw.mfg"), c.manufacturer)
            row(app.t("hw.cores"), c.cores.map { String($0) })
            row(app.t("hw.threads"), c.threads.map { String($0) })
            row(app.t("hw.maxfreq"), c.maxMhz.map { Fmt.mhz($0) })
            row(app.t("hw.cache"), "\(Fmt.cache(c.l2KB)) / \(Fmt.cache(c.l3KB))")
            row(app.t("hw.socket"), c.socket)
            row(app.t("hw.virt"), c.virtualization.map { app.t($0 ? "on" : "off") })
        }
    }

    private func gpus(_ gs: [HwGpu]) -> some View {
        Card {
            CardTitle(icon: "display", title: app.t("hw.gpu"), color: app.p.a2)
            ForEach(gs) { g in
                VStack(alignment: .leading, spacing: 6) {
                    Text(g.name).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
                    row(app.t("hw.vram"), g.vramMB.map { Fmt.mb($0) })
                    row(app.t("hw.driver"), [g.driver, g.driverDate].compactMap { $0 }.joined(separator: " · "))
                }
            }
        }
    }

    private func ram(_ r: HwRam) -> some View {
        Card {
            CardTitle(icon: "memorychip", title: app.t("hw.ram"), color: app.p.ok, trailing: r.totalGB.map { Fmt.gb($0) })
            if let s = r.slots { row(app.t("hw.slots"), "\(r.used ?? 0) / \(s)") }
            ForEach(r.modules) { m in
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text(m.slot ?? "DIMM").font(.system(size: 13, weight: .semibold)).foregroundColor(app.p.text)
                        Spacer()
                        Pill(text: [m.type, m.mhz.map { String(format: "%.0f MHz", $0) }].compactMap { $0 }.joined(separator: " · "), color: app.p.ok)
                    }
                    row(app.t("hw.mfg"), m.manufacturer)
                    row(app.t("hw.part"), m.part)
                    row(app.t("hw.size"), m.capGB.map { Fmt.gb($0) })
                }
            }
        }
    }

    private func disks(_ ds: [HwDisk]) -> some View {
        Card {
            CardTitle(icon: "internaldrive", title: app.t("hw.disks"), color: app.p.warn)
            ForEach(ds) { d in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(d.model ?? "Disk").font(.system(size: 14, weight: .semibold)).foregroundColor(app.p.text)
                        Spacer()
                        if let m = d.media { Pill(text: m, color: app.p.a1) }
                        if let b = d.bus { Pill(text: b, color: app.p.a2) }
                    }
                    row(app.t("hw.size"), d.sizeGB.map { Fmt.gb($0) })
                    row(app.t("hw.health"), d.health)
                    row("Firmware", d.firmware)
                }
            }
        }
    }

    private func monitors(_ ms: [HwMonitor]) -> some View {
        Card {
            CardTitle(icon: "display.2", title: app.t("hw.monitors"), color: app.p.a2)
            ForEach(ms) { m in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(m.name).font(.system(size: 14, weight: .semibold)).foregroundColor(app.p.text)
                        Spacer()
                        if m.current?.primary == true || m.native?.primary == true { Pill(text: app.t("hw.primary"), color: app.p.ok) }
                    }
                    row(app.t("hw.mfg"), m.manufacturer)
                    if let n = m.native, n.w > 0 { row(app.t("hw.native"), "\(n.w)×\(n.h)") }
                    if let c = m.current, c.w > 0 { row(app.t("hw.res"), "\(c.w)×\(c.h) @ \(Int(c.hz)) Hz") }
                    row(app.t("hw.diag"), m.diagonalIn.map { String(format: "%.1f\"", $0) })
                    row(app.t("hw.depth"), m.bitDepth.map { "\($0) \(app.t("hw.bits"))" })
                    row(app.t("hw.hdr"), m.hdr.map { app.t($0 ? "yes" : "no") })
                    if let lo = m.minHz, let hi = m.maxHz, hi > 0 { row(app.t("hw.range"), "\(lo)–\(hi) Hz") }
                    if let y = m.year, y > 0 { row(app.t("hw.made"), m.week.map { "\(y) · \($0) \(app.t("hw.week"))" } ?? "\(y)") }
                    row(app.t("hw.serial"), m.serial)
                }
            }
        }
    }

    private func system(_ h: Hardware) -> some View {
        Card {
            CardTitle(icon: "desktopcomputer", title: app.t("hw.system"))
            Text(h.os.caption ?? "—").font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
            row(app.t("hw.build"), [h.os.version, h.os.build, h.os.arch].compactMap { $0 }.joined(separator: " · "))
            row(app.t("hw.installed"), h.os.installDate)
            row(app.t("hw.board"), [h.board.manufacturer, h.board.product].compactMap { $0 }.joined(separator: " "))
            row(app.t("hw.bios"), [h.board.biosVendor, h.board.biosVersion, h.board.biosDate].compactMap { $0 }.joined(separator: " · "))
        }
    }
}
