import SwiftUI

struct ConnBanner: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    var body: some View {
        switch session.conn {
        case .online:
            EmptyView()
        case .connecting, .reconnecting:
            HStack(spacing: 10) {
                ProgressView().tint(app.p.warn)
                Text(app.t(session.conn == .connecting ? "conn.connecting" : "conn.reconnecting")).font(.system(size: 14, weight: .medium)).foregroundColor(app.p.text)
                Spacer()
            }
            .padding(14).background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(app.p.warn.opacity(0.14)))
        case .offline:
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "wifi.exclamationmark").foregroundColor(app.p.bad)
                    Text(session.problem.map { Strings.problemTitle($0.kind, app) } ?? app.t("conn.lost.title")).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
                }
                Text(session.problem.map { Strings.problemDetail($0, app) } ?? app.t("conn.lost.d")).font(.system(size: 13)).foregroundColor(app.p.muted)
                HStack(spacing: 10) {
                    GhostButton(title: app.t("conn.retry"), icon: "arrow.clockwise") { session.reconnectNow() }
                    GhostButton(title: app.t("conn.rescan"), icon: "qrcode.viewfinder") { app.addingPc = true }
                }
            }
            .padding(14).background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(app.p.bad.opacity(0.13)))
        case .removed:
            VStack(alignment: .leading, spacing: 8) {
                Text(app.t("conn.removed")).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
                Text(app.t("conn.removed.d")).font(.system(size: 13)).foregroundColor(app.p.muted)
                GhostButton(title: app.t("conn.rescan"), icon: "qrcode.viewfinder") { app.addingPc = true }
            }
            .padding(14).background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(app.p.bad.opacity(0.13)))
        }
    }
}

@MainActor
enum Strings {
    static func problemTitle(_ k: PairFailure, _ app: AppModel) -> String {
        switch k {
        case .noNet: return app.t("err.nonet")
        case .cellular: return app.t("err.cell")
        case .differentSubnet: return app.t("err.subnet")
        case .unreachable: return app.t("err.unreach")
        case .cert: return app.t("err.cert")
        case .expired: return app.t("err.expired")
        case .invalid: return app.t("err.invalid")
        case .denied: return app.t("err.denied")
        case .timeout: return app.t("err.timeout")
        case .busy: return app.t("err.busy")
        case .other: return app.t("err.other")
        }
    }

    static func problemDetail(_ p: Problem, _ app: AppModel) -> String {
        switch p.kind {
        case .noNet: return app.t("err.nonet.d")
        case .cellular: return app.t("err.cell.d")
        case .differentSubnet: return app.t("err.subnet.d", app.net.ip ?? "?", "?")
        case .unreachable: return app.t("err.unreach.d")
        case .cert: return app.t("err.cert.d")
        case .expired: return app.t("err.expired.d")
        case .invalid: return app.t("err.invalid.d")
        case .denied: return app.t("err.denied.d")
        case .timeout: return app.t("err.timeout.d")
        case .busy: return app.t("err.busy.d")
        case .other: return app.t("err.other.d", p.detail ?? "")
        }
    }
}

struct MonitorView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @State private var showCores = false

    var body: some View {
        Page(title: session.pcName, subtitle: subtitle) {
            ConnBanner(session: session)
            if let m = session.metrics {
                cpuCard(m)
                ForEach(m.gpus) { g in gpuCard(g) }
                ramCard(m.ram)
                if !m.disks.isEmpty { disksCard(m.disks) }
                netCard(m.net)
                sensorsCard(m)
                if let b = m.battery, b.pct != nil { batteryCard(b) }
            } else if session.conn != .offline && session.conn != .removed {
                HStack { Spacer(); ProgressView().tint(app.p.a1); Spacer() }.padding(.top, 40)
            }
        }
    }

    private var subtitle: String {
        var parts: [String] = [app.t(session.conn == .online ? "conn.online" : (session.conn == .offline ? "conn.offline" : "conn.connecting"))]
        if let l = session.latency, session.conn == .online { parts.append("\(l) ms") }
        if let h = session.host { parts.append(h) }
        if let m = session.metrics { parts.append(app.t("mon.uptime") + " " + Fmt.uptime(m.uptime)) }
        return parts.joined(separator: " · ")
    }

    private func cpuCard(_ m: Metrics) -> some View {
        let c = m.cpu
        return Card {
            CardTitle(icon: "cpu", title: app.t("mon.cpu"), trailing: c.name)
            HStack(spacing: 16) {
                Ring(value: c.load, size: 96)
                VStack(spacing: 10) {
                    HStack { Stat(label: app.t("mon.freq"), value: Fmt.mhz(c.mhz)); Stat(label: app.t("mon.temp"), value: (c.tempApprox ? "≈ " : "") + app.temp(c.tempC), color: app.p.temp(c.tempC)) }
                    HStack { Stat(label: app.t("mon.power"), value: Fmt.watts(c.powerW)); Stat(label: app.t("mon.procs"), value: "\(c.processes)") }
                }
            }
            Sparkline(values: session.history.cpu, maxValue: 100)
            if let hint = cpuHint(m) {
                Text(hint).font(.system(size: 12)).foregroundColor(app.p.warn)
            }
            if !c.cores.isEmpty {
                Button(action: { app.tap(); withAnimation { showCores.toggle() } }) {
                    HStack(spacing: 6) {
                        Text("\(app.t("mon.cores")) · \(c.logical > 0 ? c.logical : c.cores.count)")
                        Image(systemName: showCores ? "chevron.up" : "chevron.down")
                        Spacer()
                    }.font(.system(size: 13, weight: .semibold)).foregroundColor(app.p.a1)
                }
                if showCores {
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                        ForEach(Array(c.cores.enumerated()), id: \.offset) { (i, core) in
                            VStack(alignment: .leading, spacing: 4) {
                                HStack { Text("#\(i)").font(.system(size: 11)).foregroundColor(app.p.muted); Spacer(); Text(Fmt.pct(core.load)).font(.system(size: 12, weight: .semibold)).foregroundColor(app.p.text) }
                                BarMeter(pct: core.load, height: 5)
                                Text(Fmt.mhz(core.mhz)).font(.system(size: 11)).foregroundColor(app.p.faint)
                            }
                        }
                    }
                }
            }
        }
    }

    /// Why the CPU temperature is missing or only approximate, and what to do about it.
    private func cpuHint(_ m: Metrics) -> String? {
        if m.cpu.tempApprox { return app.t("mon.approx") + (m.sensors.driver ? "" : " " + app.t("mon.nodriver")) }
        if m.cpu.tempC != nil { return nil }
        if !m.sensors.admin { return app.t("mon.nocputemp") }
        if !m.sensors.driver { return app.t("mon.nodriver") }
        return app.t("mon.nosensor")
    }

    private func gpuCard(_ g: Gpu) -> some View {
        let noSensors = g.integrated && g.tempC == nil && g.coreMhz == nil
        return Card {
            CardTitle(icon: "display", title: app.t("mon.gpu"), color: app.p.a2, trailing: g.vendor)
            Text(g.name).font(.system(size: 13)).foregroundColor(app.p.muted)
            HStack(spacing: 16) {
                Ring(value: g.load ?? 0, size: 96, label: g.load == nil ? "—" : nil)
                if noSensors {
                    VStack(alignment: .leading, spacing: 8) {
                        if g.powerW != nil { Stat(label: app.t("mon.power"), value: Fmt.watts(g.powerW)) }
                        if let shared = g.sharedUsedMB { Stat(label: app.t("mon.shared"), value: Fmt.mb(shared)) }
                        Text(app.t("mon.igpu")).font(.system(size: 11)).foregroundColor(app.p.muted)
                    }.frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    VStack(spacing: 10) {
                        HStack { Stat(label: app.t("mon.freq"), value: Fmt.mhz(g.coreMhz)); Stat(label: app.t("mon.temp"), value: app.temp(g.tempC), color: app.p.temp(g.tempC)) }
                        HStack { Stat(label: app.t("mon.memclock"), value: Fmt.mhz(g.memMhz)); Stat(label: app.t("mon.power"), value: Fmt.watts(g.powerW)) }
                    }
                }
            }
            if let used = g.vramUsedMB, let total = g.vramTotalMB, total > 0 {
                VStack(alignment: .leading, spacing: 6) {
                    StatRow(label: app.t("mon.vram"), value: "\(Fmt.mb(used)) / \(Fmt.mb(total))")
                    BarMeter(pct: used / total * 100, color: app.p.a2)
                }
            }
            if g.hotspotC != nil || g.fanRpm != nil {
                HStack {
                    if g.hotspotC != nil { Stat(label: app.t("mon.hotspot"), value: app.temp(g.hotspotC)) }
                    if g.fanRpm != nil { Stat(label: app.t("mon.fan"), value: g.fanPct != nil ? "\(Fmt.rpm(g.fanRpm)) · \(Fmt.pct(g.fanPct ?? 0))" : Fmt.rpm(g.fanRpm)) }
                }
            }
            if !session.history.gpu.isEmpty { Sparkline(values: session.history.gpu, color: app.p.a2, maxValue: 100) }
        }
    }

    private func ramCard(_ r: Ram) -> some View {
        Card {
            CardTitle(icon: "memorychip", title: app.t("mon.ram"), color: app.p.ok, trailing: Fmt.mb(r.totalMB))
            HStack(spacing: 16) {
                Ring(value: r.pct, size: 96)
                VStack(spacing: 10) {
                    HStack { Stat(label: app.t("mon.used"), value: Fmt.mb(r.usedMB)); Stat(label: app.t("mon.free"), value: Fmt.mb(r.availMB)) }
                    HStack {
                        Stat(label: app.t("mon.swap"), value: r.swapTotalMB > 0 ? "\(Fmt.mb(r.swapUsedMB))" : "—")
                        Stat(label: "Cache", value: r.cachedMB.map { Fmt.mb($0) } ?? "—")
                    }
                }
            }
            Sparkline(values: session.history.ram, color: app.p.ok, maxValue: 100, height: 36)
        }
    }

    private func disksCard(_ ds: [Disk]) -> some View {
        Card {
            CardTitle(icon: "internaldrive", title: app.t("mon.disks"), color: app.p.warn)
            ForEach(ds) { d in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("\(d.name) \(d.fs ?? "")").font(.system(size: 14, weight: .semibold)).foregroundColor(app.p.text)
                        Spacer()
                        Text("\(Fmt.gb(d.usedGB)) / \(Fmt.gb(d.totalGB))").font(.system(size: 12)).foregroundColor(app.p.muted)
                    }
                    BarMeter(pct: d.pct)
                    HStack {
                        Text("\(app.t("mon.read")) \(Fmt.mbs(d.readMBs))").font(.system(size: 12)).foregroundColor(app.p.muted)
                        Spacer()
                        Text("\(app.t("mon.write")) \(Fmt.mbs(d.writeMBs))").font(.system(size: 12)).foregroundColor(app.p.muted)
                        if d.tempC != nil { Text(app.temp(d.tempC)).font(.system(size: 12, weight: .semibold)).foregroundColor(app.p.temp(d.tempC)) }
                    }
                }
            }
        }
    }

    private func netCard(_ n: NetStat) -> some View {
        Card {
            CardTitle(icon: "arrow.up.arrow.down", title: app.t("mon.net"), color: app.p.a2, trailing: n.iface)
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 4) {
                    Stat(label: "↓ " + app.t("mon.down"), value: Fmt.kbs(n.downKBs), color: app.p.a1)
                    Sparkline(values: session.history.down, color: app.p.a1, height: 34)
                }
                VStack(alignment: .leading, spacing: 4) {
                    Stat(label: "↑ " + app.t("mon.up"), value: Fmt.kbs(n.upKBs), color: app.p.a2)
                    Sparkline(values: session.history.up, color: app.p.a2, height: 34)
                }
            }
            if let ip = n.ip { StatRow(label: "IP", value: ip) }
        }
    }

    @ViewBuilder
    private func sensorsCard(_ m: Metrics) -> some View {
        let fans = m.board?.fans ?? []
        let temps = m.board?.temps ?? []
        if !fans.isEmpty || !temps.isEmpty || !m.storage.isEmpty {
            Card {
                CardTitle(icon: "fanblades", title: app.t("mon.sensors"), color: app.p.a2, trailing: m.board?.name)
                ForEach(fans) { f in StatRow(label: f.n, value: Fmt.rpm(f.rpm)) }
                ForEach(temps) { t in StatRow(label: t.n, value: app.temp(t.c), valueColor: app.p.temp(t.c)) }
                ForEach(m.storage) { s in
                    StatRow(label: s.name, value: [s.tempC.map { app.temp($0) }, s.lifeLeftPct.map { "\(Int($0))%" }].compactMap { $0 }.joined(separator: " · "))
                }
            }
        }
    }

    private func batteryCard(_ b: Battery) -> some View {
        Card {
            CardTitle(icon: "battery.100", title: app.t("mon.battery"), color: app.p.ok, trailing: (b.charging ?? false) ? app.t("mon.charging") : nil)
            HStack(spacing: 16) {
                Ring(value: b.pct ?? 0, size: 80)
                VStack(spacing: 8) {
                    if let r = b.rateW { StatRow(label: app.t("mon.power"), value: Fmt.watts(abs(r))) }
                    if let rem = b.remainingMin, rem > 0 { StatRow(label: "~", value: "\(Int(rem) / 60)h \(Int(rem) % 60)m") }
                }
            }
        }
    }
}
