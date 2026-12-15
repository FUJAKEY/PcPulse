import Foundation
import SwiftUI

enum ConnState { case connecting, online, reconnecting, offline, removed }

struct Problem { let kind: PairFailure; var detail: String? = nil }
struct Alert { let kind: String; let value: Double }

/// A live, auto-reconnecting connection to one paired PC.
@MainActor
final class PcSession: ObservableObject {
    let pc: SavedPc

    @Published var conn: ConnState = .connecting
    @Published var metrics: Metrics? = nil
    @Published var procs: [Proc] = []
    @Published var perms = Perms()
    @Published var problem: Problem? = nil
    @Published var hw: Hardware? = nil
    @Published var history = History()
    @Published var pcName: String
    @Published var host: String?
    @Published var latency: Int? = nil
    @Published var agentAdmin = false

    var cpuLimit = 90.0, gpuLimit = 85.0, alertsEnabled = true
    var onAlert: ((Alert) -> Void)?
    var onHostUsed: ((String) -> Void)?
    var netProvider: () -> NetSnapshot = { NetSnapshot() }

    private var task: Task<Void, Never>?
    private var ws: URLSessionWebSocketTask?
    private var wantProcs = false
    private var kick = false
    private var lastAlert: [String: Date] = [:]
    private(set) var client: PcClient

    init(pc: SavedPc) {
        self.pc = pc
        pcName = pc.name
        host = pc.lastHost
        client = PcClient(host: pc.lastHost ?? pc.hosts.first ?? "", port: pc.port, fp: pc.fp, token: pc.token)
    }

    func start() {
        if task != nil { return }
        task = Task { [weak self] in await self?.loop() }
    }

    func stop() {
        task?.cancel(); task = nil
        ws?.cancel(with: .goingAway, reason: nil); ws = nil
    }

    /// Called when the phone's network changed: drop the socket and reconnect right now.
    func reconnectNow() {
        kick = true
        ws?.cancel(with: .goingAway, reason: nil)
    }

    func reloadHardware() async {
        if let info = try? await client.info(refresh: true) { hw = info.hw; perms = info.perms }
    }

    func setWantProcs(_ v: Bool) {
        wantProcs = v
        sendText("{\"op\":\"sub\",\"procs\":\(v)}")
    }

    private func sendText(_ s: String) {
        ws?.send(.string(s)) { _ in }
    }

    private func candidates() -> [String] {
        let n = netProvider()
        var list: [String] = []
        if let h = host { list.append(h) }
        for h in pc.hosts where !list.contains(h) { list.append(h) }
        return list.enumerated().sorted { a, b in
            let sa = NetWatcher.sameSubnet(n.ip, n.prefix, a.element), sb = NetWatcher.sameSubnet(n.ip, n.prefix, b.element)
            if sa != sb { return sa }
            return a.offset < b.offset
        }.map { $0.element }
    }

    private func loop() async {
        var failures = 0
        while !Task.isCancelled {
            kick = false
            conn = (metrics == nil && failures == 0) ? .connecting : .reconnecting
            var connected = false
            var lastErr: Error? = nil
            for h in candidates() {
                let c = PcClient(host: h, port: pc.port, fp: pc.fp, token: pc.token)
                do {
                    let t0 = Date()
                    let hello = try await c.hello(timeout: 5)
                    latency = Int(Date().timeIntervalSince(t0) * 1000)
                    if !hello.id.isEmpty && hello.id != pc.id { throw CertMismatch() }
                    client = c
                    host = h
                    connected = try await runConnected(c, h)
                    if !connected { throw URLError(.cannotConnectToHost) }
                } catch {
                    if Task.isCancelled { return }
                    if let a = error as? ApiError, a.status == 401 { conn = .removed; return }
                    lastErr = error
                }
                if conn == .removed { return }
                if connected { break }
            }
            if Task.isCancelled { return }
            if connected {
                failures = 1
            } else {
                failures += 1
                if failures >= 2, let e = lastErr {
                    let p = Pairing.classify(e, netProvider(), pc.hosts)
                    problem = Problem(kind: p.kind, detail: p.detail)
                }
                conn = .offline
            }
            if conn != .offline { conn = .reconnecting }
            let delay = min(pow(2.0, Double(min(failures, 4))), 15.0)
            var waited = 0.0
            while waited < delay && !kick && !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 200_000_000)
                waited += 0.2
            }
        }
    }

    private func runConnected(_ c: PcClient, _ host: String) async throws -> Bool {
        let socket = c.webSocket()
        ws = socket
        var opened = false
        socket.send(.string("{\"op\":\"sub\",\"metrics\":true,\"procs\":\(wantProcs)}")) { _ in }
        let pinger = Task { [weak socket] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 15_000_000_000)
                socket?.sendPing { _ in }
            }
        }
        defer { pinger.cancel(); socket.cancel(with: .goingAway, reason: nil); ws = nil }
        do {
            while true {
                let msg = try await socket.receive()
                if !opened {
                    opened = true
                    conn = .online
                    problem = nil
                    onHostUsed?(host)
                    Task { [weak self] in await self?.loadExtras(c) }
                }
                switch msg {
                case .string(let s): handle(s)
                case .data(let d): if let s = String(data: d, encoding: .utf8) { handle(s) }
                @unknown default: break
                }
            }
        } catch {
            if let r = socket.response as? HTTPURLResponse, r.statusCode == 401 { conn = .removed }
            if !opened { throw error }
            return true
        }
    }

    private func loadExtras(_ c: PcClient) async {
        if let h = try? await c.history(), history.cpu.isEmpty { history = h }
        if let info = try? await c.info() {
            hw = info.hw; perms = info.perms
            if !info.pc.name.isEmpty { pcName = info.pc.name }
        }
    }

    private func handle(_ text: String) {
        guard let data = text.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return }
        let dec = JSONDecoder()
        switch o["t"] as? String {
        case "hello":
            if let p = o["perms"], let d = try? JSONSerialization.data(withJSONObject: p), let v = try? dec.decode(Perms.self, from: d) { perms = v }
            if let p = o["pc"], let d = try? JSONSerialization.data(withJSONObject: p), let h = try? dec.decode(PcHello.self, from: d), !h.name.isEmpty { pcName = h.name }
            if let a = (o["agent"] as? [String: Any])?["admin"] as? Bool { agentAdmin = a }
        case "m":
            if let m = try? dec.decode(Metrics.self, from: data) { metrics = m; appendHistory(m); checkAlerts(m) }
        case "p":
            if let p = try? dec.decode(ProcSnapshot.self, from: data) { procs = p.procs }
        default: break
        }
    }

    private func appendHistory(_ m: Metrics) {
        func add(_ l: [Double], _ v: Double?) -> [Double] {
            guard let v = v else { return l }
            let n = l + [v]
            return n.count > 300 ? Array(n.suffix(300)) : n
        }
        var h = history
        let gpu = m.gpus.max { ($0.load ?? -1) < ($1.load ?? -1) }
        h.cpu = add(h.cpu, m.cpu.load); h.gpu = add(h.gpu, gpu?.load); h.ram = add(h.ram, m.ram.pct)
        h.cpuTemp = add(h.cpuTemp, m.cpu.tempC); h.gpuTemp = add(h.gpuTemp, gpu?.tempC)
        h.down = add(h.down, m.net.downKBs); h.up = add(h.up, m.net.upKBs)
        history = h
    }

    private func checkAlerts(_ m: Metrics) {
        guard alertsEnabled else { return }
        let now = Date()
        func fire(_ key: String, _ a: Alert) {
            if now.timeIntervalSince(lastAlert[key] ?? .distantPast) > 120 { lastAlert[key] = now; onAlert?(a) }
        }
        if let t = m.cpu.tempC, t >= cpuLimit { fire("cpu", Alert(kind: "cpu", value: t)) }
        if let t = m.gpus.compactMap({ $0.tempC }).max(), t >= gpuLimit { fire("gpu", Alert(kind: "gpu", value: t)) }
        if m.ram.pct >= 95 { fire("ram", Alert(kind: "ram", value: m.ram.pct)) }
    }

    /// Pre-fills the state (demo mode / screenshots; does not touch the network).
    func seed(metrics: Metrics?, procs: [Proc], hw: Hardware?, history: History, conn: ConnState = .online) {
        self.metrics = metrics; self.procs = procs; self.hw = hw; self.history = history; self.conn = conn; latency = 7
    }
}
