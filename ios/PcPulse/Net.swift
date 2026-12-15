import Foundation
import Network
import Darwin

enum NetKind { case wifi, ethernet, cellular, none }

struct NetSnapshot: Equatable {
    var kind: NetKind = .none
    var vpn = false
    var ip: String? = nil
    var prefix = 24
    var isLan: Bool { kind == .wifi || kind == .ethernet }
}

/// Watches connectivity and exposes the LAN address of the phone.
final class NetWatcher {
    private let monitor = NWPathMonitor()
    var onChange: ((NetSnapshot) -> Void)?

    func start() {
        monitor.pathUpdateHandler = { [weak self] path in
            let s = NetWatcher.compute(path)
            DispatchQueue.main.async { self?.onChange?(s) }
        }
        monitor.start(queue: DispatchQueue(label: "pcpulse.net"))
    }

    func stop() { monitor.cancel() }

    static func compute(_ path: NWPath) -> NetSnapshot {
        var snap = NetSnapshot()
        let hasWifi = path.usesInterfaceType(.wifi) || path.availableInterfaces.contains { $0.type == .wifi }
        let hasEth = path.usesInterfaceType(.wiredEthernet)
        let hasCell = path.usesInterfaceType(.cellular)
        if let (ip, prefix) = localIPv4() {
            snap.ip = ip; snap.prefix = prefix
            snap.kind = hasEth && !hasWifi ? .ethernet : .wifi
        } else if hasWifi {
            snap.kind = .wifi
        } else if hasEth {
            snap.kind = .ethernet
        } else if hasCell || path.status == .satisfied {
            snap.kind = .cellular
        }
        return snap
    }

    /// IPv4 address and prefix length of the Wi-Fi / Ethernet interface (en*), ignoring link-local addresses.
    static func localIPv4() -> (String, Int)? {
        var ifap: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifap) == 0, let first = ifap else { return nil }
        defer { freeifaddrs(ifap) }
        var best: (String, Int, Int)? = nil
        var cur: UnsafeMutablePointer<ifaddrs>? = first
        while let p = cur {
            let ifa = p.pointee
            cur = ifa.ifa_next
            guard let addr = ifa.ifa_addr, addr.pointee.sa_family == UInt8(AF_INET) else { continue }
            let name = String(cString: ifa.ifa_name)
            guard name.hasPrefix("en") || name.hasPrefix("bridge") else { continue }
            var buf = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            guard getnameinfo(addr, socklen_t(addr.pointee.sa_len), &buf, socklen_t(buf.count), nil, 0, NI_NUMERICHOST) == 0 else { continue }
            let ip = String(cString: buf)
            if ip.hasPrefix("169.254.") { continue }
            var prefix = 24
            if let nm = ifa.ifa_netmask {
                prefix = nm.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { UInt32(bigEndian: $0.pointee.sin_addr.s_addr).nonzeroBitCount }
            }
            let rank = name == "en0" ? 0 : 1
            if best == nil || rank < best!.2 { best = (ip, prefix, rank) }
        }
        guard let b = best else { return nil }
        return (b.0, b.1)
    }

    static func ipToInt(_ ip: String) -> UInt32? {
        let parts = ip.split(separator: ".").compactMap { UInt32($0) }
        guard parts.count == 4, parts.allSatisfy({ $0 < 256 }) else { return nil }
        return (parts[0] << 24) | (parts[1] << 16) | (parts[2] << 8) | parts[3]
    }

    static func isIpv4(_ s: String) -> Bool { ipToInt(s) != nil }

    static func sameSubnet(_ phoneIp: String?, _ prefix: Int, _ pcIp: String) -> Bool {
        guard let phoneIp = phoneIp, let a = ipToInt(phoneIp), let b = ipToInt(pcIp) else { return false }
        let p = min(max(prefix, 8), 32)
        let mask: UInt32 = p == 32 ? 0xFFFF_FFFF : ~(UInt32(0xFFFF_FFFF) >> UInt32(p))
        return (a & mask) == (b & mask)
    }
}

// MARK: - QR payload

struct QrPayload: Equatable {
    var id: String, name: String, port: Int, hosts: [String], fp: String, code: String
}

enum QrParser {
    static func parse(_ text: String) -> QrPayload? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard t.hasPrefix("pcpulse://pair"), let qIdx = t.firstIndex(of: "?") else { return nil }
        var q: [String: String] = [:]
        for part in t[t.index(after: qIdx)...].split(separator: "&") {
            guard let eq = part.firstIndex(of: "=") else { continue }
            let k = String(part[part.startIndex..<eq]).removingPercentEncoding ?? ""
            let v = String(part[part.index(after: eq)...]).replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? ""
            q[k] = v
        }
        guard let id = q["id"], let fp = q["f"], let code = q["c"] else { return nil }
        let hosts = (q["h"] ?? "").split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        if hosts.isEmpty { return nil }
        return QrPayload(id: id, name: q["n"] ?? "PC", port: Int(q["p"] ?? "") ?? 47821, hosts: hosts, fp: fp, code: code)
    }
}

// MARK: - Pairing

enum PairFailure { case noNet, cellular, differentSubnet, unreachable, cert, expired, invalid, denied, timeout, busy, other }

struct PairError: Error {
    let kind: PairFailure
    var detail: String? = nil
}

enum PairProgress {
    case checkingNet, finding(String), waitingApproval, success(SavedPc)
}

enum Pairing {
    static func preflight(_ net: NetSnapshot) -> PairFailure? {
        if net.kind == .none { return .noNet }
        if net.kind == .cellular { return .cellular }
        return nil
    }

    static func subnetMismatch(_ net: NetSnapshot, _ hosts: [String]) -> Bool {
        let v4 = hosts.filter { NetWatcher.isIpv4($0) }
        guard !v4.isEmpty, let ip = net.ip else { return false }
        return !v4.contains { NetWatcher.sameSubnet(ip, net.prefix, $0) }
    }

    static func classify(_ e: Error, _ net: NetSnapshot, _ hosts: [String]) -> PairError {
        if let p = e as? PairError { return p }
        if e is CertMismatch { return PairError(kind: .cert) }
        if let a = e as? ApiError {
            switch a.code {
            case "code_expired": return PairError(kind: .expired)
            case "code_invalid": return PairError(kind: .invalid)
            case "denied": return PairError(kind: .denied)
            case "approval_timeout": return PairError(kind: .timeout)
            case "busy": return PairError(kind: .busy)
            default: return PairError(kind: .other, detail: a.message)
            }
        }
        if let u = e as? URLError {
            switch u.code {
            case .serverCertificateUntrusted, .secureConnectionFailed, .clientCertificateRejected, .serverCertificateHasBadDate, .serverCertificateNotYetValid, .serverCertificateHasUnknownRoot:
                return PairError(kind: .cert)
            default:
                return PairError(kind: subnetMismatch(net, hosts) ? .differentSubnet : .unreachable, detail: u.localizedDescription)
            }
        }
        return PairError(kind: .other, detail: e.localizedDescription)
    }

    /// Tries every advertised address (same-subnet first), pairs on the first one that answers and returns the saved PC.
    static func pair(qr: QrPayload, net: NetSnapshot, deviceName: String, deviceId: String, model: String,
                     progress: @escaping (PairProgress) -> Void) async throws -> SavedPc {
        progress(.checkingNet)
        if let f = preflight(net) { throw PairError(kind: f) }
        let ordered = qr.hosts.sorted { a, b in
            NetWatcher.sameSubnet(net.ip, net.prefix, a) && !NetWatcher.sameSubnet(net.ip, net.prefix, b)
        }
        var lastErr: Error? = nil
        var chosen: PcClient? = nil
        for h in ordered {
            progress(.finding(h))
            let c = PcClient(host: h, port: qr.port, fp: qr.fp)
            do {
                let hello = try await c.hello()
                if !hello.id.isEmpty && hello.id != qr.id { throw PairError(kind: .cert) }
                chosen = c
                break
            } catch {
                if error is CancellationError { throw error }
                lastErr = error
            }
        }
        guard let client = chosen else { throw classify(lastErr ?? URLError(.cannotConnectToHost), net, qr.hosts) }
        progress(.waitingApproval)
        do {
            let (token, pc) = try await client.pair(code: qr.code.replacingOccurrences(of: " ", with: ""), deviceId: deviceId, deviceName: deviceName, model: model)
            let saved = SavedPc(id: qr.id, name: pc.name.isEmpty ? qr.name : pc.name, hosts: qr.hosts, port: qr.port, fp: qr.fp, token: token,
                                lastConnected: Date().timeIntervalSince1970 * 1000, lastHost: client.host)
            progress(.success(saved))
            return saved
        } catch {
            if error is CancellationError { throw error }
            throw classify(error, net, qr.hosts)
        }
    }
}
