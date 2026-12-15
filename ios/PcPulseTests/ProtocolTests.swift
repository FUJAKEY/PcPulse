import XCTest
@testable import PcPulse

final class ProtocolTests: XCTestCase {
    func testQrParsing() {
        let q = QrParser.parse("pcpulse://pair?v=1&id=abc&n=My%20PC&p=47821&h=192.168.1.5,10.0.0.7&f=FPR_x-1&c=ABCD-1234")
        XCTAssertNotNil(q)
        XCTAssertEqual(q?.id, "abc")
        XCTAssertEqual(q?.name, "My PC")
        XCTAssertEqual(q?.hosts, ["192.168.1.5", "10.0.0.7"])
        XCTAssertEqual(q?.fp, "FPR_x-1")
        XCTAssertEqual(q?.code, "ABCD-1234")
        XCTAssertEqual(q?.port, 47821)
    }

    func testQrRejectsForeignCodes() {
        XCTAssertNil(QrParser.parse("https://example.com"))
        XCTAssertNil(QrParser.parse("pcpulse://pair?v=1&id=abc"))
        XCTAssertNil(QrParser.parse("pcpulse://pair?id=a&f=b&c=d&h="))
    }

    func testSubnetMath() {
        XCTAssertTrue(NetWatcher.sameSubnet("192.168.1.42", 24, "192.168.1.5"))
        XCTAssertFalse(NetWatcher.sameSubnet("192.168.1.42", 24, "192.168.2.5"))
        XCTAssertTrue(NetWatcher.sameSubnet("10.0.3.9", 16, "10.0.200.1"))
        XCTAssertFalse(NetWatcher.sameSubnet(nil, 24, "10.0.0.1"))
        XCTAssertTrue(NetWatcher.isIpv4("1.2.3.4"))
        XCTAssertFalse(NetWatcher.isIpv4("fe80::1"))
    }

    func testLenientMetricsDecoding() throws {
        let json = """
        {"t":"m","ts":1700000000000,"uptime":3600,"cpu":{"name":"X","load":12.5,"mhz":3400,"cores":[{"load":1},{"load":2,"mhz":3000}]},
         "gpus":[{"name":"G","load":50,"tempC":60.5,"unknownField":true}],"ram":{"totalMB":16384,"pct":50},
         "disks":[{"name":"C:","pct":10}],"net":{"downKBs":10},"future":{"x":1}}
        """
        let m = try JSONDecoder().decode(Metrics.self, from: Data(json.utf8))
        XCTAssertEqual(m.cpu.load, 12.5)
        XCTAssertEqual(m.cpu.cores.count, 2)
        XCTAssertEqual(m.gpus.first?.tempC, 60.5)
        XCTAssertNil(m.gpus.first?.hotspotC)
        XCTAssertEqual(m.ram.pct, 50)
        XCTAssertEqual(m.ram.swapTotalMB, 0)
        XCTAssertNil(m.battery)
        XCTAssertEqual(m.disks.first?.name, "C:")
    }

    func testEmptyObjectsDecodeToDefaults() throws {
        let m = try JSONDecoder().decode(Metrics.self, from: Data("{}".utf8))
        XCTAssertEqual(m.cpu.load, 0)
        XCTAssertTrue(m.gpus.isEmpty)
        let i = try JSONDecoder().decode(InfoResponse.self, from: Data("{\"perms\":{\"run\":true}}".utf8))
        XCTAssertTrue(i.perms.run)
        XCTAssertTrue(i.perms.control)
    }

    func testFingerprintEncodingIsBase64UrlWithoutPadding() {
        let s = b64url(Data([0xfb, 0xff, 0xfe, 0x01]))
        XCTAssertEqual(s, "-__-AQ")
    }

    func testPairErrorClassification() {
        let net = NetSnapshot(kind: .wifi, vpn: false, ip: "192.168.1.9", prefix: 24)
        XCTAssertEqual(Pairing.classify(ApiError(status: 400, code: "code_expired", message: ""), net, ["192.168.1.5"]).kind, .expired)
        XCTAssertEqual(Pairing.classify(ApiError(status: 403, code: "denied", message: ""), net, ["192.168.1.5"]).kind, .denied)
        XCTAssertEqual(Pairing.classify(CertMismatch(), net, ["192.168.1.5"]).kind, .cert)
        XCTAssertEqual(Pairing.classify(URLError(.timedOut), net, ["10.1.1.1"]).kind, .differentSubnet)
        XCTAssertEqual(Pairing.classify(URLError(.timedOut), net, ["192.168.1.5"]).kind, .unreachable)
        XCTAssertEqual(Pairing.preflight(NetSnapshot(kind: .cellular)), .cellular)
        XCTAssertEqual(Pairing.preflight(NetSnapshot(kind: .none)), .noNet)
    }

    func testStringsFallBackToEnglishAndFormat() {
        XCTAssertEqual(tr("en", "tab.monitor"), "Monitor")
        XCTAssertEqual(tr("ru", "tab.monitor"), "Монитор")
        XCTAssertEqual(tr("en", "tasks.count", [5]), "processes: 5")
        XCTAssertEqual(tr("en", "no.such.key"), "no.such.key")
    }
}
