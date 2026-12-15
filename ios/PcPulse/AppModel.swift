import SwiftUI
import UIKit

struct ToastMsg: Identifiable, Equatable {
    let id = UUID()
    let text: String
    let error: Bool
}

@MainActor
final class AppModel: ObservableObject {
    private let d = UserDefaults.standard

    let deviceId: String

    @Published var theme: String { didSet { d.set(theme, forKey: "theme") } }
    @Published var lang: String { didSet { d.set(lang, forKey: "lang") } }
    @Published var fahrenheit: Bool { didSet { d.set(fahrenheit, forKey: "fahrenheit") } }
    @Published var keepScreenOn: Bool { didSet { d.set(keepScreenOn, forKey: "keepScreenOn"); UIApplication.shared.isIdleTimerDisabled = keepScreenOn } }
    @Published var haptics: Bool { didSet { d.set(haptics, forKey: "haptics") } }
    @Published var alertsOn: Bool { didSet { d.set(alertsOn, forKey: "alertsOn"); session?.alertsEnabled = alertsOn } }
    @Published var cpuLimit: Double { didSet { d.set(cpuLimit, forKey: "cpuLimit"); session?.cpuLimit = cpuLimit } }
    @Published var gpuLimit: Double { didSet { d.set(gpuLimit, forKey: "gpuLimit"); session?.gpuLimit = gpuLimit } }
    @Published var pcs: [SavedPc] = []
    @Published var activePc: String? { didSet { d.set(activePc, forKey: "activePc") } }
    @Published var session: PcSession? = nil
    @Published var net = NetSnapshot()
    @Published var toast: ToastMsg? = nil
    @Published var addingPc = false
    @Published var tab = 0
    private let watcher = NetWatcher()
    let demo: Bool

    init() {
        let args = CommandLine.arguments
        demo = args.contains("-demo")
        if let id = d.string(forKey: "deviceId") { deviceId = id } else {
            let id = UUID().uuidString
            d.set(id, forKey: "deviceId"); deviceId = id
        }
        theme = d.string(forKey: "theme") ?? "aurora"
        lang = d.string(forKey: "lang") ?? "en"
        fahrenheit = d.bool(forKey: "fahrenheit")
        keepScreenOn = d.object(forKey: "keepScreenOn") as? Bool ?? true
        haptics = d.object(forKey: "haptics") as? Bool ?? true
        alertsOn = d.object(forKey: "alertsOn") as? Bool ?? true
        cpuLimit = d.object(forKey: "cpuLimit") as? Double ?? 90
        gpuLimit = d.object(forKey: "gpuLimit") as? Double ?? 85
        activePc = d.string(forKey: "activePc")
        if let data = d.data(forKey: "pcs"), let list = try? JSONDecoder().decode([SavedPc].self, from: data) { pcs = list }

        if demo {
            if let i = args.firstIndex(of: "-theme"), i + 1 < args.count { theme = args[i + 1] }
            if let i = args.firstIndex(of: "-lang"), i + 1 < args.count { lang = args[i + 1] }
            if let i = args.firstIndex(of: "-tab"), i + 1 < args.count { tab = Int(args[i + 1]) ?? 0 }
            let s = Demo.session()
            pcs = [s.pc]; activePc = s.pc.id; session = s
            net = NetSnapshot(kind: .wifi, vpn: false, ip: "192.168.1.42", prefix: 24)
        } else {
            net = NetSnapshot()
            watcher.onChange = { [weak self] snap in
                guard let self = self else { return }
                let changed = snap != self.net
                self.net = snap
                if changed, snap.isLan { self.session?.reconnectNow() }
            }
            watcher.start()
            UIApplication.shared.isIdleTimerDisabled = keepScreenOn
            if let pc = activePcValue() { connect(pc) }
        }
    }

    var p: Palette { Palettes.byId(theme) }
    var resolvedLang: String {
        if lang == "ru" || lang == "en" { return lang }
        let l = Locale.current.language.languageCode?.identifier ?? "en"
        return ["ru", "uk", "be"].contains(l) ? "ru" : "en"
    }
    func t(_ key: String, _ args: CVarArg...) -> String { tr(resolvedLang, key, args) }

    func activePcValue() -> SavedPc? { pcs.first { $0.id == activePc } ?? pcs.first }

    private func persist() {
        if let data = try? JSONEncoder().encode(pcs) { d.set(data, forKey: "pcs") }
    }

    func connect(_ pc: SavedPc) {
        session?.stop()
        let s = PcSession(pc: pc)
        s.cpuLimit = cpuLimit; s.gpuLimit = gpuLimit; s.alertsEnabled = alertsOn
        s.netProvider = { [weak self] in self?.net ?? NetSnapshot() }
        s.onHostUsed = { [weak self] h in self?.touch(pc.id, host: h) }
        s.onAlert = { [weak self] a in self?.fireAlert(a) }
        session = s
        activePc = pc.id
        s.start()
    }

    func add(_ pc: SavedPc) {
        pcs = pcs.filter { $0.id != pc.id } + [pc]
        persist()
        addingPc = false
        connect(pc)
    }

    func forget(_ id: String) {
        if let pc = pcs.first(where: { $0.id == id }) {
            // Best effort: tell the PC to drop this device.
            Task.detached { let c = PcClient(host: pc.lastHost ?? pc.hosts.first ?? "", port: pc.port, fp: pc.fp, token: pc.token); try? await c.unpair() }
        }
        if session?.pc.id == id { session?.stop(); session = nil }
        pcs = pcs.filter { $0.id != id }
        persist()
        if activePc == id { activePc = pcs.first?.id }
        if session == nil, let pc = activePcValue() { connect(pc) }
    }

    private func touch(_ id: String, host: String) {
        pcs = pcs.map { var x = $0; if x.id == id { x.lastConnected = Date().timeIntervalSince1970 * 1000; x.lastHost = host }; return x }
        persist()
    }

    func disconnect() { session?.stop(); session = nil }

    func show(_ text: String, error: Bool = false) {
        let m = ToastMsg(text: text, error: error)
        toast = m
        Task { try? await Task.sleep(nanoseconds: 2_600_000_000); if toast == m { toast = nil } }
        if haptics { UINotificationFeedbackGenerator().notificationOccurred(error ? .error : .success) }
    }

    func tap() { if haptics { UIImpactFeedbackGenerator(style: .light).impactOccurred() } }

    func temp(_ c: Double?) -> String { Fmt.temp(c, fahrenheit: fahrenheit) }

    func apiMessage(_ e: Error) -> String {
        if let a = e as? ApiError {
            if a.code == "protected" { return t("tasks.protected") }
            if a.code == "access_denied" { return t("tasks.denied") }
            if a.code == "forbidden" { return t("tasks.noPerm") }
            if a.status == 404 { return t("tasks.gone") }
            return a.message
        }
        return e.localizedDescription
    }

    private func fireAlert(_ a: Alert) {
        let v = a.kind == "ram" ? Fmt.pct(a.value) : temp(a.value)
        show(t("mon.alert.\(a.kind)", v), error: true)
    }

    var deviceName: String { UIDevice.current.name }
    var deviceModel: String { UIDevice.current.model }
}
