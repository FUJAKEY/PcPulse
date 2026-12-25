import SwiftUI

struct Card<Content: View>: View {
    @EnvironmentObject var app: AppModel
    var padding: CGFloat = 16
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 12) { content() }
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(app.p.card))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(app.p.stroke, lineWidth: 1))
    }
}

struct CardTitle: View {
    @EnvironmentObject var app: AppModel
    let icon: String, title: String
    var color: Color? = nil
    var trailing: String? = nil
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundColor(color ?? app.p.a1)
                .frame(width: 30, height: 30)
                .background(Circle().fill((color ?? app.p.a1).opacity(0.16)))
            Text(title).font(.system(size: 15, weight: .semibold)).foregroundColor(app.p.text)
            Spacer()
            if let t = trailing { Text(t).font(.system(size: 12)).foregroundColor(app.p.muted) }
        }
    }
}

struct Ring: View {
    @EnvironmentObject var app: AppModel
    let value: Double          // 0...100
    var size: CGFloat = 92
    var label: String? = nil
    var body: some View {
        let v = min(max(value, 0), 100) / 100
        ZStack {
            Circle().stroke(app.p.track, lineWidth: size * 0.11)
            Circle().trim(from: 0, to: CGFloat(v))
                .stroke(app.p.load(value), style: StrokeStyle(lineWidth: size * 0.11, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.easeOut(duration: 0.4), value: v)
            Text(label ?? String(format: "%.0f%%", value))
                .font(.system(size: size * 0.24, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
        }
        .frame(width: size, height: size)
    }
}

struct Sparkline: View {
    @EnvironmentObject var app: AppModel
    let values: [Double]
    var color: Color? = nil
    var maxValue: Double? = nil
    var height: CGFloat = 44

    var body: some View {
        let c = color ?? app.p.a1
        GeometryReader { geo in
            let pts = values.suffix(120)
            let hi = max(maxValue ?? (pts.max() ?? 1), 0.0001)
            let w = geo.size.width, h = geo.size.height
            let n = max(pts.count - 1, 1)
            let xy: [CGPoint] = pts.enumerated().map { (i, v) in
                CGPoint(x: w * CGFloat(i) / CGFloat(n), y: h - h * CGFloat(min(max(v / hi, 0), 1)))
            }
            ZStack {
                if xy.count > 1 {
                    Path { p in
                        p.move(to: CGPoint(x: xy[0].x, y: h))
                        for pt in xy { p.addLine(to: pt) }
                        p.addLine(to: CGPoint(x: xy[xy.count - 1].x, y: h))
                        p.closeSubpath()
                    }.fill(LinearGradient(colors: [c.opacity(0.35), c.opacity(0)], startPoint: .top, endPoint: .bottom))
                    Path { p in
                        p.move(to: xy[0])
                        for pt in xy.dropFirst() { p.addLine(to: pt) }
                    }.stroke(c, style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                }
            }
        }
        .frame(height: height)
    }
}

struct BarMeter: View {
    @EnvironmentObject var app: AppModel
    let pct: Double
    var color: Color? = nil
    var height: CGFloat = 8
    var body: some View {
        GeometryReader { g in
            ZStack(alignment: .leading) {
                Capsule().fill(app.p.track)
                Capsule().fill(color ?? app.p.load(pct)).frame(width: max(g.size.width * CGFloat(min(max(pct, 0), 100) / 100), height))
            }
        }.frame(height: height)
    }
}

struct StatRow: View {
    @EnvironmentObject var app: AppModel
    let label: String, value: String
    var valueColor: Color? = nil
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label).font(.system(size: 13)).foregroundColor(app.p.muted)
            Spacer(minLength: 12)
            Text(value).font(.system(size: 14, weight: .semibold, design: .rounded)).foregroundColor(valueColor ?? app.p.text)
                .multilineTextAlignment(.trailing)
        }
    }
}

struct Stat: View {
    @EnvironmentObject var app: AppModel
    let label: String, value: String
    var color: Color? = nil
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.system(size: 11)).foregroundColor(app.p.muted).lineLimit(1)
            Text(value).font(.system(size: 17, weight: .bold, design: .rounded)).foregroundColor(color ?? app.p.text).lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct Pill: View {
    let text: String
    let color: Color
    var body: some View {
        Text(text).font(.system(size: 11, weight: .semibold)).foregroundColor(color)
            .padding(.horizontal, 9).padding(.vertical, 4)
            .background(Capsule().fill(color.opacity(0.16)))
    }
}

struct PrimaryButton: View {
    @EnvironmentObject var app: AppModel
    let title: String
    var icon: String? = nil
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button(action: { app.tap(); action() }) {
            HStack(spacing: 8) {
                if let i = icon { Image(systemName: i) }
                Text(title).lineLimit(1).minimumScaleFactor(0.8)
            }
            .font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
            .frame(maxWidth: .infinity).padding(.vertical, 15)
            .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(app.p.accent))
            .opacity(enabled ? 1 : 0.45)
        }.disabled(!enabled)
    }
}

struct GhostButton: View {
    @EnvironmentObject var app: AppModel
    let title: String
    var icon: String? = nil
    var color: Color? = nil
    var enabled = true
    let action: () -> Void
    var body: some View {
        let c = color ?? app.p.text
        Button(action: { app.tap(); action() }) {
            HStack(spacing: 6) {
                if let i = icon { Image(systemName: i).font(.system(size: 14, weight: .semibold)) }
                if !title.isEmpty { Text(title).lineLimit(1).minimumScaleFactor(0.7) }
            }
            .font(.system(size: 14, weight: .semibold)).foregroundColor(c)
            .frame(maxWidth: .infinity).padding(.vertical, 12)
            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.cardHi))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(app.p.stroke, lineWidth: 1))
            .opacity(enabled ? 1 : 0.45)
        }.disabled(!enabled)
    }
}

struct Logo: View {
    var size: CGFloat = 64
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.25, style: .continuous)
                .fill(LinearGradient(colors: [Color(argb: 0xFF7C5CFF), Color(argb: 0xFF22D3EE)], startPoint: .topLeading, endPoint: .bottomTrailing))
            Path { p in
                let s = size / 256
                p.move(to: CGPoint(x: 34 * s, y: 134 * s)); p.addLine(to: CGPoint(x: 78 * s, y: 134 * s))
                p.addLine(to: CGPoint(x: 104 * s, y: 58 * s)); p.addLine(to: CGPoint(x: 148 * s, y: 198 * s))
                p.addLine(to: CGPoint(x: 175 * s, y: 134 * s)); p.addLine(to: CGPoint(x: 222 * s, y: 134 * s))
            }.stroke(Color.white, style: StrokeStyle(lineWidth: size * 0.078, lineCap: .round, lineJoin: .round))
        }
        .frame(width: size, height: size)
    }
}

struct AppBackground: View {
    @EnvironmentObject var app: AppModel
    var body: some View {
        ZStack {
            app.p.background
            RadialGradient(colors: [app.p.a1.opacity(0.22), .clear], center: .topLeading, startRadius: 0, endRadius: 420)
            RadialGradient(colors: [app.p.a2.opacity(0.12), .clear], center: .bottomTrailing, startRadius: 0, endRadius: 460)
        }.ignoresSafeArea()
    }
}

struct ToastView: View {
    @EnvironmentObject var app: AppModel
    var body: some View {
        VStack {
            Spacer()
            if let t = app.toast {
                Text(t.text).font(.system(size: 14, weight: .medium)).foregroundColor(.white).multilineTextAlignment(.center)
                    .padding(.horizontal, 18).padding(.vertical, 12)
                    .background(Capsule().fill((t.error ? app.p.bad : Color.black).opacity(0.9)))
                    .padding(.bottom, 96).padding(.horizontal, 24)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.85), value: app.toast)
        .allowsHitTesting(false)
    }
}

/// Page scaffold: gradient background, scroll view and a large title.
struct Page<Content: View>: View {
    @EnvironmentObject var app: AppModel
    let title: String
    var subtitle: String? = nil
    @ViewBuilder var content: () -> Content
    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(.system(size: 30, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                        if let s = subtitle { Text(s).font(.system(size: 13)).foregroundColor(app.p.muted) }
                    }.padding(.top, 8)
                    content()
                }
                .padding(.horizontal, 16).padding(.bottom, 24)
            }
            .scrollDismissesKeyboard(.interactively)
            .clipped() // keep scrolled content from running under the status bar
        }
    }
}

struct SectionLabel: View {
    @EnvironmentObject var app: AppModel
    let text: String
    var body: some View {
        Text(text.uppercased()).font(.system(size: 12, weight: .semibold)).foregroundColor(app.p.faint).padding(.top, 6).padding(.leading, 4)
    }
}
