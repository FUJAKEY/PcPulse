import Foundation
import CryptoKit
import Security

/// The TLS certificate of the PC does not match the pinned fingerprint.
struct CertMismatch: Error {}

struct ApiError: Error, LocalizedError {
    let status: Int, code: String, message: String
    var errorDescription: String? { message }
}

func b64url(_ d: Data) -> String {
    d.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
}

func leafFingerprint(_ trust: SecTrust) -> String? {
    guard let chain = SecTrustCopyCertificateChain(trust) as? [SecCertificate], let leaf = chain.first else { return nil }
    let der = SecCertificateCopyData(leaf) as Data
    return b64url(Data(SHA256.hash(data: der)))
}

/// Trusts exactly one certificate (by SHA-256 fingerprint). With `fp == nil` it only records the fingerprint it sees (trust on first use).
final class PinDelegate: NSObject, URLSessionDelegate {
    let fp: String?
    private(set) var seen: String?
    private(set) var mismatch = false

    init(fp: String?) { self.fp = fp }

    func urlSession(_ session: URLSession, didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        guard challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              let trust = challenge.protectionSpace.serverTrust else {
            completionHandler(.performDefaultHandling, nil)
            return
        }
        guard let got = leafFingerprint(trust) else {
            mismatch = true
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
        }
        seen = got
        if fp == nil || fp == got {
            completionHandler(.useCredential, URLCredential(trust: trust))
        } else {
            mismatch = true
            completionHandler(.cancelAuthenticationChallenge, nil)
        }
    }
}

final class PcClient {
    let host: String
    let port: Int
    let fp: String
    var token: String?
    private let delegate: PinDelegate
    private let session: URLSession
    private let wsSession: URLSession

    init(host: String, port: Int, fp: String?, token: String? = nil) {
        self.host = host; self.port = port; self.fp = fp ?? ""; self.token = token
        delegate = PinDelegate(fp: fp)
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 12
        cfg.waitsForConnectivity = false
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: nil)
        let wcfg = URLSessionConfiguration.ephemeral
        wcfg.timeoutIntervalForRequest = 3600
        wcfg.waitsForConnectivity = false
        wsSession = URLSession(configuration: wcfg, delegate: delegate, delegateQueue: nil)
    }

    deinit { session.invalidateAndCancel(); wsSession.invalidateAndCancel() }

    var seenFingerprint: String? { delegate.seen }
    var certMismatch: Bool { delegate.mismatch }

    var base: String { "https://\(host.contains(":") ? "[\(host)]" : host):\(port)" }

    private func make(_ path: String, method: String = "GET", body: [String: Any]? = nil, timeout: TimeInterval = 12) -> URLRequest {
        var r = URLRequest(url: URL(string: base + path)!)
        r.httpMethod = method
        r.timeoutInterval = timeout
        if let t = token { r.setValue("Bearer \(t)", forHTTPHeaderField: "Authorization") }
        if let body = body {
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
            r.httpBody = try? JSONSerialization.data(withJSONObject: body)
        }
        return r
    }

    private func send(_ r: URLRequest) async throws -> Data {
        do {
            let (data, resp) = try await session.data(for: r)
            if let h = resp as? HTTPURLResponse, !(200..<300).contains(h.statusCode) {
                var code = "http_\(h.statusCode)", msg = "HTTP \(h.statusCode)"
                if let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] {
                    code = (o["error"] as? String) ?? code
                    msg = (o["message"] as? String) ?? msg
                }
                throw ApiError(status: h.statusCode, code: code, message: msg)
            }
            return data
        } catch let e as URLError {
            if delegate.mismatch { throw CertMismatch() }
            throw e
        }
    }

    private func decode<T: Decodable>(_ type: T.Type, _ data: Data) throws -> T { try JSONDecoder().decode(T.self, from: data) }

    func hello(timeout: TimeInterval = 5) async throws -> PcHello { try decode(PcHello.self, try await send(make("/api/hello", timeout: timeout))) }
    func info(refresh: Bool = false) async throws -> InfoResponse { try decode(InfoResponse.self, try await send(make("/api/info" + (refresh ? "?refresh=1" : "")))) }
    func history() async throws -> History { try decode(History.self, try await send(make("/api/history"))) }
    func procDetail(_ pid: Int) async throws -> ProcDetail { try decode(ProcDetail.self, try await send(make("/api/process/\(pid)"))) }

    func pair(code: String, deviceId: String, deviceName: String, model: String) async throws -> (String, PcHello) {
        let body: [String: Any] = ["code": code, "deviceId": deviceId, "deviceName": deviceName, "model": model]
        let data = try await send(make("/api/pair", method: "POST", body: body, timeout: 100)) // approval on the PC can take a while
        guard let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let token = o["token"] as? String else {
            throw ApiError(status: 500, code: "bad_response", message: "no token")
        }
        var pc = PcHello()
        if let p = o["pc"], let pd = try? JSONSerialization.data(withJSONObject: p), let h = try? decode(PcHello.self, pd) { pc = h }
        return (token, pc)
    }

    @discardableResult
    func post(_ path: String, _ body: [String: Any] = [:], timeout: TimeInterval = 12) async throws -> Data {
        try await send(make(path, method: "POST", body: body, timeout: timeout))
    }

    func procAction(_ pid: Int, _ action: String, tree: Bool = false, level: String? = nil) async throws {
        var b: [String: Any] = [:]
        if tree { b["tree"] = true }
        if let l = level { b["level"] = l }
        try await post("/api/process/\(pid)/\(action)", b)
    }
    func power(_ action: String, delaySec: Int = 0) async throws { try await post("/api/power", ["action": action, "delay": delaySec]) }
    func media(_ key: String, repeatCount: Int = 1) async throws { try await post("/api/media", ["key": key, "repeat": repeatCount]) }
    func screenshot(width: Int = 1600, quality: Int = 70, monitor: Int = -1) async throws -> Data {
        try await send(make("/api/screenshot?w=\(width)&q=\(quality)&monitor=\(monitor)", timeout: 30))
    }
    func clipboardGet() async throws -> String {
        let d = try await send(make("/api/clipboard"))
        return ((try? JSONSerialization.jsonObject(with: d)) as? [String: Any])?["text"] as? String ?? ""
    }
    func clipboardSet(_ text: String) async throws { try await post("/api/clipboard", ["text": text]) }
    func run(_ cmd: String) async throws { try await post("/api/run", ["command": cmd]) }
    func message(_ text: String, title: String) async throws { try await post("/api/message", ["text": text, "title": title]) }
    func unpair() async throws { try await post("/api/unpair") }

    func webSocket() -> URLSessionWebSocketTask {
        let t = wsSession.webSocketTask(with: make("/api/ws", timeout: 3600).replacingScheme())
        t.resume()
        return t
    }
}

private extension URLRequest {
    /// `make()` builds https:// URLs; the WebSocket task wants wss://.
    func replacingScheme() -> URLRequest {
        var r = self
        if let u = url, var c = URLComponents(url: u, resolvingAgainstBaseURL: false) {
            c.scheme = "wss"
            r.url = c.url
        }
        return r
    }
}

/// Learns the certificate fingerprint of a PC at `host:port` (trust on first use, used by manual pairing; the one-time code authenticates the PC).
func fetchFingerprint(host: String, port: Int) async throws -> String {
    let c = PcClient(host: host, port: port, fp: nil)
    _ = try await c.hello(timeout: 6)
    guard let s = c.seenFingerprint else { throw CertMismatch() }
    return s
}
