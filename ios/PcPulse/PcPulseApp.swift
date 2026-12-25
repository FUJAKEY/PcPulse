import SwiftUI

@main
struct PcPulseApp: App {
    @StateObject private var app = AppModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(app)
                .preferredColorScheme(app.p.scheme)
                .tint(app.p.a1)
        }
    }
}

struct RootView: View {
    @EnvironmentObject var app: AppModel

    var body: some View {
        ZStack {
            if let s = app.session {
                MainTabs(session: s)
            } else {
                OnboardingView()
            }
            ToastView()
        }
        .keyboardDoneButton()
        .onAppear { KeyboardDismisser.shared.install() }
        .fullScreenCover(isPresented: $app.addingPc) { OnboardingView(canClose: true).environmentObject(app).preferredColorScheme(app.p.scheme) }
    }
}

struct MainTabs: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession

    var body: some View {
        TabView(selection: $app.tab) {
            MonitorView(session: session).tabItem { Label(app.t("tab.monitor"), systemImage: "waveform.path.ecg") }.tag(0)
            TasksView(session: session).tabItem { Label(app.t("tab.tasks"), systemImage: "list.bullet.rectangle") }.tag(1)
            HardwareView(session: session).tabItem { Label(app.t("tab.hardware"), systemImage: "cpu") }.tag(2)
            ControlView(session: session).tabItem { Label(app.t("tab.control"), systemImage: "slider.horizontal.3") }.tag(3)
            SettingsView(session: session).tabItem { Label(app.t("tab.settings"), systemImage: "ellipsis.circle") }.tag(4)
        }
        .toolbarBackground(.visible, for: .tabBar)
        .toolbarBackground(app.p.bg2, for: .tabBar)
        .toolbarColorScheme(app.p.scheme, for: .tabBar)
    }
}
