import SwiftUI

struct SettingsView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @State private var forgetId: String? = nil
    @State private var showAbout = false
    @State private var showDiag = false

    var body: some View {
        Page(title: app.t("set.title")) {
            ConnBanner(session: session)
            pcsCard
            themeCard
            generalCard
            alertsCard
            Card(padding: 0) {
                navRow("stethoscope", app.t("set.diag"), app.t("set.diag.d")) { showDiag = true }
                Divider().background(app.p.stroke)
                navRow("info.circle", app.t("set.about"), nil) { showAbout = true }
            }
        }
        .sheet(isPresented: $showAbout) { AboutView().environmentObject(app) }
        .sheet(isPresented: $showDiag) { DiagnosticsView(session: session).environmentObject(app) }
        .alert(app.t("set.pcs.forgetConfirm"), isPresented: Binding(get: { forgetId != nil }, set: { if !$0 { forgetId = nil } })) {
            Button(app.t("set.pcs.forget"), role: .destructive) { if let id = forgetId { app.forget(id) }; forgetId = nil }
            Button(app.t("cancel"), role: .cancel) { forgetId = nil }
        }
    }

    private func navRow(_ icon: String, _ title: String, _ sub: String?, _ action: @escaping () -> Void) -> some View {
        Button(action: { app.tap(); action() }) {
            HStack(spacing: 12) {
                Image(systemName: icon).foregroundColor(app.p.a1).frame(width: 30)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
                    if let s = sub { Text(s).font(.system(size: 12)).foregroundColor(app.p.muted).multilineTextAlignment(.leading) }
                }
                Spacer()
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(app.p.faint)
            }.padding(16)
        }
    }

    private var pcsCard: some View {
        Card {
            CardTitle(icon: "desktopcomputer", title: app.t("set.pcs"))
            ForEach(app.pcs) { pc in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(pc.name).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
                        Text(pc.lastHost ?? pc.hosts.first ?? "").font(.system(size: 12)).foregroundColor(app.p.muted)
                    }
                    Spacer()
                    if pc.id == session.pc.id { Pill(text: app.t("set.pcs.current"), color: app.p.ok) }
                    else { Button(app.t("set.pcs.connect")) { app.connect(pc) }.font(.system(size: 13, weight: .semibold)).foregroundColor(app.p.a1) }
                    Button(action: { forgetId = pc.id }) { Image(systemName: "trash").foregroundColor(app.p.bad) }
                }
            }
            GhostButton(title: app.t("set.pcs.add"), icon: "plus") { app.addingPc = true }
        }
    }

    private var themeCard: some View {
        Card {
            CardTitle(icon: "paintpalette", title: app.t("set.theme"), color: app.p.a2)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 72), spacing: 10)], spacing: 10) {
                ForEach(Palettes.all, id: \.id) { pal in
                    Button(action: { app.tap(); app.theme = pal.id }) {
                        VStack(spacing: 6) {
                            ZStack {
                                RoundedRectangle(cornerRadius: 14, style: .continuous).fill(pal.background)
                                Circle().fill(pal.accent).frame(width: 24, height: 24)
                            }
                            .frame(height: 52)
                            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(app.theme == pal.id ? app.p.a1 : app.p.stroke, lineWidth: app.theme == pal.id ? 2.5 : 1))
                            Text(app.t("theme.\(pal.id)")).font(.system(size: 11, weight: .medium)).foregroundColor(app.p.muted).lineLimit(1).minimumScaleFactor(0.7)
                        }
                    }
                }
            }
        }
    }

    private func toggle(_ title: String, _ binding: Binding<Bool>) -> some View {
        Toggle(isOn: binding) { Text(title).font(.system(size: 15)).foregroundColor(app.p.text) }.tint(app.p.a1)
    }

    private var generalCard: some View {
        Card {
            CardTitle(icon: "slider.horizontal.3", title: app.t("set.appearance"))
            VStack(alignment: .leading, spacing: 6) {
                Text(app.t("set.lang")).font(.system(size: 13)).foregroundColor(app.p.muted)
                Picker("", selection: $app.lang) {
                    Text(app.t("set.lang.system")).tag("system")
                    Text("English").tag("en")
                    Text("Русский").tag("ru")
                }.pickerStyle(.segmented)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(app.t("set.temp")).font(.system(size: 13)).foregroundColor(app.p.muted)
                Picker("", selection: $app.fahrenheit) { Text("°C").tag(false); Text("°F").tag(true) }.pickerStyle(.segmented)
            }
            toggle(app.t("set.screenOn"), $app.keepScreenOn)
            toggle(app.t("set.haptics"), $app.haptics)
        }
    }

    private var alertsCard: some View {
        Card {
            CardTitle(icon: "bell.badge", title: app.t("set.alerts"), color: app.p.warn)
            toggle(app.t("set.alerts.on"), $app.alertsOn)
            if app.alertsOn {
                VStack(alignment: .leading, spacing: 4) {
                    StatRow(label: app.t("set.cpuLimit"), value: app.temp(app.cpuLimit))
                    Slider(value: $app.cpuLimit, in: 60...100, step: 1).tint(app.p.a1)
                    StatRow(label: app.t("set.gpuLimit"), value: app.temp(app.gpuLimit))
                    Slider(value: $app.gpuLimit, in: 60...100, step: 1).tint(app.p.a2)
                }
            }
        }
    }
}

struct AboutView: View {
    @EnvironmentObject var app: AppModel
    @Environment(\.dismiss) private var dismiss
    private var version: String { Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0" }

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(spacing: 16) {
                    HStack { Spacer(); Button(app.t("close")) { dismiss() }.foregroundColor(app.p.muted) }
                    Logo(size: 88)
                    Text("PcPulse").font(.system(size: 30, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                    Text(app.t("about.tag")).font(.system(size: 14)).foregroundColor(app.p.muted)
                    Pill(text: "\(app.t("about.version")) \(version)", color: app.p.a1)
                    Card {
                        Text(app.t("about.desc")).font(.system(size: 14)).foregroundColor(app.p.text)
                        Text(app.t("about.privacy")).font(.system(size: 13)).foregroundColor(app.p.muted)
                        Text(app.t("about.pair")).font(.system(size: 13, weight: .semibold)).foregroundColor(app.p.a1)
                    }
                    Card {
                        CardTitle(icon: "sparkles", title: app.t("about.features"))
                        ForEach(["about.f1", "about.f2", "about.f3", "about.f4", "about.f5", "about.f6"], id: \.self) { k in
                            HStack(alignment: .top, spacing: 8) {
                                Image(systemName: "checkmark").font(.system(size: 11, weight: .bold)).foregroundColor(app.p.ok).padding(.top, 3)
                                Text(app.t(k)).font(.system(size: 13)).foregroundColor(app.p.text)
                            }
                        }
                    }
                }.padding(20)
            }
        }
    }
}

struct DiagnosticsView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @Environment(\.dismiss) private var dismiss
    @State private var running = false
    @State private var reach: Bool? = nil
    @State private var latency: Int? = nil

    private var netName: String {
        switch app.net.kind {
        case .wifi: return app.t("diag.wifi")
        case .ethernet: return app.t("diag.eth")
        case .cellular: return app.t("diag.cell")
        case .none: return app.t("diag.noneNet")
        }
    }

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Text(app.t("diag.title")).font(.system(size: 26, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                        Spacer()
                        Button(app.t("close")) { dismiss() }.foregroundColor(app.p.muted)
                    }
                    Card {
                        CardTitle(icon: "iphone", title: app.t("diag.phone"))
                        StatRow(label: app.t("diag.type"), value: netName)
                        StatRow(label: app.t("diag.ip"), value: app.net.ip ?? "—")
                    }
                    Card {
                        CardTitle(icon: "desktopcomputer", title: app.t("diag.pc"), color: app.p.a2)
                        StatRow(label: app.t("diag.via"), value: session.host ?? "—")
                        let same = session.pc.hosts.contains { NetWatcher.sameSubnet(app.net.ip, app.net.prefix, $0) }
                        StatRow(label: app.t("diag.same"), value: app.t(same ? "yes" : "no"), valueColor: same ? app.p.ok : app.p.warn)
                        if let r = reach {
                            StatRow(label: app.t("diag.reach"), value: app.t(r ? "diag.reachable" : "diag.unreachable"), valueColor: r ? app.p.ok : app.p.bad)
                        }
                        if let l = latency { StatRow(label: app.t("diag.latency"), value: "\(l) ms") }
                    }
                    PrimaryButton(title: app.t(running ? "diag.running" : "diag.run"), icon: "waveform.path.ecg", enabled: !running) { run() }
                }.padding(20)
            }
        }
    }

    private func run() {
        running = true
        let pc = session.pc
        let hosts = session.host.map { [$0] + pc.hosts.filter { $0 != session.host } } ?? pc.hosts
        Task {
            defer { running = false }
            reach = false; latency = nil
            for h in hosts {
                let c = PcClient(host: h, port: pc.port, fp: pc.fp, token: pc.token)
                let t0 = Date()
                if (try? await c.hello(timeout: 4)) != nil {
                    reach = true; latency = Int(Date().timeIntervalSince(t0) * 1000); return
                }
            }
        }
    }
}
