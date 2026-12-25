import SwiftUI
import UIKit
import AVFoundation

// MARK: - QR scanner

final class ScannerVC: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    private let session = AVCaptureSession()
    private var preview: AVCaptureVideoPreviewLayer?
    private var finished = false
    var onCode: ((String) -> Void)?
    var onDenied: (() -> Void)?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: setup()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { ok in
                DispatchQueue.main.async { if ok { self.setup() } else { self.onDenied?() } }
            }
        default: onDenied?()
        }
    }

    private func setup() {
        guard let dev = AVCaptureDevice.default(for: .video), let input = try? AVCaptureDeviceInput(device: dev) else { onDenied?(); return }
        if session.canAddInput(input) { session.addInput(input) }
        let out = AVCaptureMetadataOutput()
        if session.canAddOutput(out) {
            session.addOutput(out)
            out.setMetadataObjectsDelegate(self, queue: .main)
            out.metadataObjectTypes = [.qr]
        }
        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        layer.frame = view.bounds
        view.layer.addSublayer(layer)
        preview = layer
        DispatchQueue.global(qos: .userInitiated).async { self.session.startRunning() }
    }

    override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); preview?.frame = view.bounds }
    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        if session.isRunning { session.stopRunning() }
    }

    func setTorch(_ on: Bool) {
        guard let dev = AVCaptureDevice.default(for: .video), dev.hasTorch else { return }
        try? dev.lockForConfiguration()
        dev.torchMode = on ? .on : .off
        dev.unlockForConfiguration()
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objs: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !finished, let o = objs.first as? AVMetadataMachineReadableCodeObject, let s = o.stringValue else { return }
        finished = true
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        onCode?(s)
    }
}

struct QRScannerView: UIViewControllerRepresentable {
    var torch: Bool
    var onCode: (String) -> Void
    var onDenied: () -> Void

    func makeUIViewController(context: Context) -> ScannerVC {
        let vc = ScannerVC()
        vc.onCode = onCode; vc.onDenied = onDenied
        return vc
    }
    func updateUIViewController(_ vc: ScannerVC, context: Context) { vc.setTorch(torch) }
}

// MARK: - Onboarding

struct OnboardingView: View {
    @EnvironmentObject var app: AppModel
    var canClose = false
    @State private var scanning = false
    @State private var manual = false
    @State private var payload: QrPayload? = nil
    @State private var badQr = false

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(spacing: 22) {
                    HStack {
                        Spacer()
                        if canClose { Button(app.t("close")) { app.addingPc = false }.foregroundColor(app.p.muted) }
                    }
                    Logo(size: 84).padding(.top, 10)
                    Text(app.t("welcome.title")).font(.system(size: 34, weight: .bold, design: .rounded)).multilineTextAlignment(.center).foregroundColor(app.p.text)
                    Text(app.t("welcome.sub")).font(.system(size: 15)).multilineTextAlignment(.center).foregroundColor(app.p.muted).padding(.horizontal, 8)
                    Card {
                        step(1, app.t("welcome.step1"), "desktopcomputer")
                        step(2, app.t("welcome.step2"), "wifi")
                        step(3, app.t("welcome.step3"), "qrcode.viewfinder")
                    }
                    PrimaryButton(title: app.t("welcome.connect"), icon: "qrcode.viewfinder") { scanning = true }
                    Button(action: { manual = true }) {
                        Text(app.t("welcome.manual")).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.a1)
                    }
                    if !app.pcs.isEmpty && !canClose {
                        SectionLabel(text: app.t("welcome.hasPcs"))
                        ForEach(app.pcs) { pc in
                            Button(action: { app.connect(pc) }) {
                                HStack { Image(systemName: "desktopcomputer").foregroundColor(app.p.a1); Text(pc.name).foregroundColor(app.p.text); Spacer() }
                                    .padding(14).background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.card))
                            }
                        }
                    }
                }
                .padding(20)
            }
        }
        .fullScreenCover(isPresented: $scanning) { scannerScreen }
        .sheet(isPresented: $manual) { ManualPairView(onPayload: { p in manual = false; DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { payload = p } }).environmentObject(app) }
        .sheet(item: Binding(get: { payload.map { PayloadBox(qr: $0) } }, set: { if $0 == nil { payload = nil } })) { b in
            PairView(qr: b.qr).environmentObject(app)
        }
        .alert(app.t("err.notqr"), isPresented: $badQr) { Button(app.t("ok"), role: .cancel) {} } message: { Text(app.t("err.notqr.d")) }
    }

    private func step(_ n: Int, _ text: String, _ icon: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).font(.system(size: 16, weight: .semibold)).foregroundColor(app.p.a1)
                .frame(width: 36, height: 36).background(Circle().fill(app.p.a1.opacity(0.16)))
            Text("\(n). \(text)").font(.system(size: 14)).foregroundColor(app.p.text)
            Spacer()
        }
    }

    private var scannerScreen: some View {
        ScannerScreen(
            onCode: { s in
                scanning = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) {
                    if let qr = QrParser.parse(s) { payload = qr } else { badQr = true }
                }
            },
            onClose: { scanning = false },
            onManual: { scanning = false; DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { manual = true } }
        ).environmentObject(app)
    }
}

struct PayloadBox: Identifiable, Equatable {
    let qr: QrPayload
    var id: String { qr.id + qr.code }
}

struct ScannerScreen: View {
    @EnvironmentObject var app: AppModel
    let onCode: (String) -> Void
    let onClose: () -> Void
    let onManual: () -> Void
    @State private var torch = false
    @State private var denied = false

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if denied {
                VStack(spacing: 16) {
                    Image(systemName: "camera.fill").font(.system(size: 40)).foregroundColor(.white)
                    Text(app.t("scan.noPerm")).foregroundColor(.white).multilineTextAlignment(.center)
                    PrimaryButton(title: app.t("scan.grant")) {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }.padding(.horizontal, 40)
                }.padding()
            } else {
                QRScannerView(torch: torch, onCode: onCode, onDenied: { denied = true }).ignoresSafeArea()
                RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(Color.white.opacity(0.9), lineWidth: 3).frame(width: 250, height: 250)
            }
            VStack {
                HStack {
                    Button(action: onClose) { Image(systemName: "xmark").font(.system(size: 18, weight: .bold)).foregroundColor(.white).frame(width: 44, height: 44).background(Circle().fill(Color.black.opacity(0.5))) }
                    Spacer()
                    Text(app.t("scan.title")).font(.system(size: 17, weight: .semibold)).foregroundColor(.white)
                    Spacer()
                    Button(action: { torch.toggle() }) { Image(systemName: torch ? "flashlight.on.fill" : "flashlight.off.fill").foregroundColor(.white).frame(width: 44, height: 44).background(Circle().fill(Color.black.opacity(0.5))) }
                }.padding()
                Spacer()
                VStack(spacing: 10) {
                    Text(app.t("scan.hint")).font(.system(size: 14)).foregroundColor(.white).multilineTextAlignment(.center)
                    HStack(spacing: 6) {
                        Image(systemName: netIcon).font(.system(size: 12))
                        Text(netText).font(.system(size: 12, weight: .semibold))
                    }.foregroundColor(netColor).padding(.horizontal, 12).padding(.vertical, 6).background(Capsule().fill(Color.black.opacity(0.55)))
                    Button(action: onManual) { Text(app.t("scan.manual")).font(.system(size: 15, weight: .semibold)).foregroundColor(.white).underline() }
                }
                .padding(18).frame(maxWidth: .infinity).background(Color.black.opacity(0.55))
            }
        }
    }

    private var netIcon: String { app.net.isLan ? "wifi" : "wifi.slash" }
    private var netText: String {
        switch app.net.kind {
        case .wifi, .ethernet: return app.t("scan.net.wifi", app.net.ip ?? "?")
        case .cellular: return app.t("scan.net.cell")
        case .none: return app.t("scan.net.none")
        }
    }
    private var netColor: Color { app.net.isLan ? Color(argb: 0xFF34D399) : Color(argb: 0xFFFBBF24) }
}

// MARK: - Manual pairing (IP + code)

struct ManualPairView: View {
    @EnvironmentObject var app: AppModel
    let onPayload: (QrPayload) -> Void
    @State private var ip = ""
    @State private var port = "47821"
    @State private var code = ""
    @State private var busy = false
    @State private var error: String? = nil

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text(app.t("manual.title")).font(.system(size: 26, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                    Text(app.t("manual.hint")).font(.system(size: 14)).foregroundColor(app.p.muted)
                    field(app.t("manual.ip"), $ip, keyboard: .numbersAndPunctuation)
                    field(app.t("manual.port"), $port, keyboard: .numberPad)
                    field(app.t("manual.code"), $code, keyboard: .asciiCapable)
                    if let e = error { Text(e).font(.system(size: 13)).foregroundColor(app.p.bad) }
                    PrimaryButton(title: app.t("manual.connect"), enabled: !busy && !ip.isEmpty && !code.isEmpty) { go() }
                }.padding(20)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .keyboardDoneButton()
    }

    private func field(_ label: String, _ text: Binding<String>, keyboard: UIKeyboardType) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.system(size: 12, weight: .semibold)).foregroundColor(app.p.muted)
            TextField("", text: text).keyboardType(keyboard).textInputAutocapitalization(.characters).autocorrectionDisabled(true).foregroundColor(app.p.text)
                .padding(12).background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.card))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(app.p.stroke, lineWidth: 1))
        }
    }

    private func go() {
        busy = true; error = nil
        let host = ip.trimmingCharacters(in: .whitespaces)
        let prt = Int(port) ?? 47821
        let c = code.trimmingCharacters(in: .whitespaces).uppercased()
        Task {
            defer { busy = false }
            do {
                let fp = try await fetchFingerprint(host: host, port: prt)
                let hello = try await PcClient(host: host, port: prt, fp: fp).hello()
                onPayload(QrPayload(id: hello.id, name: hello.name.isEmpty ? "PC" : hello.name, port: prt, hosts: [host], fp: fp, code: c))
            } catch {
                let p = Pairing.classify(error, app.net, [host])
                error_(p)
            }
        }
    }

    private func error_(_ p: PairError) {
        error = Strings.problemTitle(p.kind, app) + ". " + Strings.problemDetail(Problem(kind: p.kind, detail: p.detail), app)
    }
}

// MARK: - Pairing progress / result

struct PairView: View {
    @EnvironmentObject var app: AppModel
    let qr: QrPayload
    @State private var stage = 0      // 0 net, 1 find, 2 approve, 3 done
    @State private var foundHost = ""
    @State private var failure: PairError? = nil
    @State private var saved: SavedPc? = nil
    @State private var task: Task<Void, Never>? = nil
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text(app.t("pair.title")).font(.system(size: 26, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                    Text(qr.name).font(.system(size: 15)).foregroundColor(app.p.muted)
                    if let f = failure { failureView(f) } else if let s = saved { successView(s) } else { progressView }
                }.padding(20)
            }
        }
        .onAppear { start() }
        .onDisappear { task?.cancel() }
        .interactiveDismissDisabled(failure == nil && saved == nil)
    }

    private var progressView: some View {
        Card {
            stepRow(0, app.t("pair.step.net"))
            stepRow(1, app.t("pair.step.find") + (foundHost.isEmpty ? "" : " · \(foundHost)"))
            stepRow(2, app.t("pair.step.approve"))
            if stage == 2 { Text(app.t("pair.approveHint")).font(.system(size: 13)).foregroundColor(app.p.muted) }
        }
    }

    private func stepRow(_ i: Int, _ text: String) -> some View {
        HStack(spacing: 12) {
            if stage > i { Image(systemName: "checkmark.circle.fill").foregroundColor(app.p.ok) }
            else if stage == i { ProgressView().tint(app.p.a1) }
            else { Image(systemName: "circle").foregroundColor(app.p.faint) }
            Text(text).font(.system(size: 15, weight: stage == i ? .semibold : .regular)).foregroundColor(stage >= i ? app.p.text : app.p.faint)
            Spacer()
        }
    }

    private func successView(_ s: SavedPc) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "checkmark.circle.fill").font(.system(size: 64)).foregroundColor(app.p.ok).frame(maxWidth: .infinity)
            Text(app.t("pair.success")).font(.system(size: 22, weight: .bold, design: .rounded)).foregroundColor(app.p.text).frame(maxWidth: .infinity)
            Text(app.t("pair.success.sub")).font(.system(size: 14)).foregroundColor(app.p.muted).frame(maxWidth: .infinity)
            PrimaryButton(title: app.t("pair.open"), icon: "arrow.right") { app.add(s); dismiss() }
        }
    }

    private func failureView(_ f: PairError) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Card {
                HStack(spacing: 10) {
                    Image(systemName: "exclamationmark.triangle.fill").foregroundColor(app.p.bad)
                    Text(Strings.problemTitle(f.kind, app)).font(.system(size: 17, weight: .bold)).foregroundColor(app.p.text)
                }
                Text(detail(f)).font(.system(size: 14)).foregroundColor(app.p.muted)
            }
            Card {
                CardTitle(icon: "checklist", title: app.t("pair.checklist"))
                ForEach(["check.sameWifi", "check.noVpn", "check.newQr", "check.fw", "check.guest"], id: \.self) { k in
                    HStack(alignment: .top, spacing: 8) {
                        Image(systemName: "circle").font(.system(size: 8)).padding(.top, 6).foregroundColor(app.p.faint)
                        Text(app.t(k)).font(.system(size: 13)).foregroundColor(app.p.text)
                    }
                }
            }
            Card {
                StatRow(label: app.t("pair.netInfo"), value: app.net.ip ?? app.t("scan.net.none"))
                StatRow(label: app.t("pair.pcInfo"), value: qr.hosts.joined(separator: ", "))
            }
            HStack(spacing: 10) {
                GhostButton(title: app.t("pair.scanNew")) { dismiss() }
                PrimaryButton(title: app.t("pair.tryAgain")) { failure = nil; stage = 0; start() }
            }
        }
    }

    private func detail(_ f: PairError) -> String {
        if f.kind == .differentSubnet { return app.t("err.subnet.d", app.net.ip ?? "?", qr.hosts.joined(separator: ", ")) }
        return Strings.problemDetail(Problem(kind: f.kind, detail: f.detail), app)
    }

    private func start() {
        task?.cancel()
        task = Task {
            do {
                let s = try await Pairing.pair(qr: qr, net: app.net, deviceName: app.deviceName, deviceId: app.deviceId, model: app.deviceModel) { p in
                    DispatchQueue.main.async {
                        switch p {
                        case .checkingNet: stage = 0
                        case .finding(let h): stage = 1; foundHost = h
                        case .waitingApproval: stage = 2
                        case .success: stage = 3
                        }
                    }
                }
                saved = s
            } catch {
                if error is CancellationError { return }
                failure = Pairing.classify(error, app.net, qr.hosts)
            }
        }
    }
}
