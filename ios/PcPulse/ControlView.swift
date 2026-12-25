import SwiftUI
import UIKit

private struct PowerAct: Identifiable {
    let id: String, key: String, icon: String
    let danger: Bool, confirm: Bool
}

struct ControlView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @State private var pending: PowerAct? = nil
    @State private var delayMin = 0
    @State private var clip = ""
    @State private var runText = ""
    @State private var msgText = ""
    @State private var shot: UIImage? = nil
    @State private var shotBusy = false
    @State private var monitor = -1

    private let actions: [PowerAct] = [
        PowerAct(id: "lock", key: "ctl.lock", icon: "lock", danger: false, confirm: false),
        PowerAct(id: "sleep", key: "ctl.sleep", icon: "moon", danger: false, confirm: true),
        PowerAct(id: "screen_off", key: "ctl.screenoff", icon: "display.trianglebadge.exclamationmark", danger: false, confirm: false),
        PowerAct(id: "hibernate", key: "ctl.hibernate", icon: "snowflake", danger: false, confirm: true),
        PowerAct(id: "restart", key: "ctl.restart", icon: "arrow.triangle.2.circlepath", danger: true, confirm: true),
        PowerAct(id: "shutdown", key: "ctl.shutdown", icon: "power", danger: true, confirm: true),
        PowerAct(id: "logoff", key: "ctl.logoff", icon: "rectangle.portrait.and.arrow.right", danger: false, confirm: true),
        PowerAct(id: "cancel", key: "ctl.cancel", icon: "xmark.circle", danger: false, confirm: false),
    ]

    var body: some View {
        Page(title: app.t("tab.control"), subtitle: session.pcName) {
            ConnBanner(session: session)
            mediaCard
            powerCard
            screenCard
            clipCard
            if session.perms.run { runCard }
            messageCard
        }
        .sheet(item: $pending) { a in confirmSheet(a).environmentObject(app) }
    }

    private func send(_ op: @escaping () async throws -> Void) {
        Task {
            do { try await op(); app.show(app.t("ctl.sent")) } catch { app.show(app.apiMessage(error), error: true) }
        }
    }

    private func disabled() -> some View {
        Text(app.t("ctl.noPerm")).font(.system(size: 13)).foregroundColor(app.p.muted)
    }

    private func round(_ icon: String, _ size: CGFloat, filled: Bool = false, _ action: @escaping () -> Void) -> some View {
        Button(action: { app.tap(); action() }) {
            Image(systemName: icon).font(.system(size: size * 0.38, weight: .semibold)).foregroundColor(filled ? .white : app.p.text)
                .frame(width: size, height: size)
                .background(Circle().fill(filled ? AnyShapeStyle(app.p.accent) : AnyShapeStyle(app.p.cardHi)))
                .overlay(Circle().stroke(app.p.stroke, lineWidth: filled ? 0 : 1))
        }
    }

    private var mediaCard: some View {
        Card {
            CardTitle(icon: "music.note", title: app.t("ctl.media"))
            if !session.perms.media { disabled() } else {
                HStack(spacing: 22) {
                    Spacer()
                    round("backward.fill", 52) { send { try await session.client.media("prev") } }
                    round("playpause.fill", 68, filled: true) { send { try await session.client.media("playpause") } }
                    round("forward.fill", 52) { send { try await session.client.media("next") } }
                    Spacer()
                }
                HStack(spacing: 10) {
                    GhostButton(title: "", icon: "speaker.wave.1") { send { try await session.client.media("voldown", repeatCount: 2) } }
                    GhostButton(title: "", icon: "speaker.slash") { send { try await session.client.media("mute") } }
                    GhostButton(title: "", icon: "speaker.wave.3") { send { try await session.client.media("volup", repeatCount: 2) } }
                }
            }
        }
    }

    private var powerCard: some View {
        Card {
            CardTitle(icon: "power", title: app.t("ctl.power"), color: app.p.bad)
            if !session.perms.power { disabled() } else {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                    ForEach(actions) { a in
                        GhostButton(title: app.t(a.key), icon: a.icon, color: a.danger ? app.p.bad : nil) {
                            if a.confirm { delayMin = 0; pending = a } else { send { try await session.client.power(a.id) } }
                        }
                    }
                }
            }
        }
    }

    private func confirmSheet(_ a: PowerAct) -> some View {
        ZStack {
            AppBackground()
            VStack(alignment: .leading, spacing: 16) {
                Text(app.t("ctl.confirm", app.t(a.key))).font(.system(size: 22, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                Text(app.t("ctl.confirm.d", session.pcName)).font(.system(size: 14)).foregroundColor(app.p.muted)
                if a.id == "shutdown" || a.id == "restart" || a.id == "sleep" || a.id == "hibernate" {
                    HStack {
                        Text(app.t("ctl.delay")).foregroundColor(app.p.muted)
                        Picker("", selection: $delayMin) {
                            Text(app.t("ctl.now")).tag(0)
                            ForEach([1, 5, 10, 30, 60], id: \.self) { m in Text("\(m) \(app.t("ctl.min"))").tag(m) }
                        }.pickerStyle(.menu).tint(app.p.a1)
                        Spacer()
                    }
                }
                HStack(spacing: 10) {
                    GhostButton(title: app.t("cancel")) { pending = nil }
                    PrimaryButton(title: app.t(a.key), icon: a.icon) {
                        let d = delayMin * 60
                        pending = nil
                        send { try await session.client.power(a.id, delaySec: d) }
                    }
                }
                Spacer()
            }.padding(20)
        }.presentationDetents([.height(300)])
    }

    private var screenCard: some View {
        Card {
            CardTitle(icon: "camera.viewfinder", title: app.t("ctl.screen"), color: app.p.a2)
            if !session.perms.screenshot { disabled() } else {
                if let img = shot {
                    Image(uiImage: img).resizable().scaledToFit().clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    HStack(spacing: 10) {
                        ShareLink(item: Image(uiImage: img), preview: SharePreview("PcPulse", image: Image(uiImage: img))) {
                            Label(app.t("ctl.shot.share"), systemImage: "square.and.arrow.up").font(.system(size: 14, weight: .semibold)).foregroundColor(app.p.text)
                                .frame(maxWidth: .infinity).padding(.vertical, 12)
                                .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.cardHi))
                        }
                        GhostButton(title: app.t("ctl.shot.save"), icon: "square.and.arrow.down") {
                            UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                            app.show(app.t("ctl.shot.saved"))
                        }
                    }
                }
                PrimaryButton(title: app.t("ctl.shot"), icon: "camera", enabled: !shotBusy) {
                    shotBusy = true
                    Task {
                        defer { shotBusy = false }
                        do {
                            let data = try await session.client.screenshot(monitor: monitor)
                            if let i = UIImage(data: data) { shot = i } else { app.show(app.t("ctl.shot.fail"), error: true) }
                        } catch { app.show(app.apiMessage(error), error: true) }
                    }
                }
            }
        }
    }

    private func field(_ placeholder: String, _ text: Binding<String>) -> some View {
        TextField(placeholder, text: text, axis: .vertical).lineLimit(1...4)
            .accessibilityIdentifier("controlField")
            .textInputAutocapitalization(.never).autocorrectionDisabled(true).foregroundColor(app.p.text)
            .padding(12).background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.card))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(app.p.stroke, lineWidth: 1))
    }

    private var clipCard: some View {
        Card {
            CardTitle(icon: "doc.on.clipboard", title: app.t("ctl.clip"))
            if !session.perms.clipboard { disabled() } else {
                field(app.t("ctl.clip.hint"), $clip)
                HStack(spacing: 10) {
                    GhostButton(title: app.t("ctl.clip.send"), icon: "arrow.up.doc") {
                        let text = clip.isEmpty ? (UIPasteboard.general.string ?? "") : clip
                        send { try await session.client.clipboardSet(text) }
                    }
                    GhostButton(title: app.t("ctl.clip.get"), icon: "arrow.down.doc") {
                        Task {
                            do { let t = try await session.client.clipboardGet(); clip = t; UIPasteboard.general.string = t; app.show(app.t("ctl.clip.copied")) }
                            catch { app.show(app.apiMessage(error), error: true) }
                        }
                    }
                }
            }
        }
    }

    private var runCard: some View {
        Card {
            CardTitle(icon: "terminal", title: app.t("ctl.run"), color: app.p.warn)
            field(app.t("ctl.run.hint"), $runText)
            PrimaryButton(title: app.t("ctl.run.go"), icon: "play.fill", enabled: !runText.isEmpty) {
                let c = runText
                send { try await session.client.run(c) }
            }
        }
    }

    private var messageCard: some View {
        Card {
            CardTitle(icon: "text.bubble", title: app.t("ctl.message"), color: app.p.a2)
            field(app.t("ctl.msg.hint"), $msgText)
            PrimaryButton(title: app.t("ctl.msg.send"), icon: "paperplane", enabled: !msgText.isEmpty) {
                let m = msgText
                send { try await session.client.message(m, title: "PcPulse"); msgText = "" }
            }
        }
    }
}
