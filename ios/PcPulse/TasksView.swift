import SwiftUI

private enum SortKey: String, CaseIterable { case cpu, gpu, mem, name, pid }

private struct Row: Identifiable {
    let id: String
    let name: String
    let cpu: Double, gpu: Double?, mem: Double
    let count: Int
    let procs: [Proc]
}

struct TasksView: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    @State private var query = ""
    @State private var sort: SortKey = .cpu
    @State private var group = false
    @State private var expanded: Set<String> = []
    @State private var selected: Proc? = nil

    private var rows: [Row] {
        var list = session.procs
        if !query.isEmpty {
            let q = query.lowercased()
            list = list.filter { $0.name.lowercased().contains(q) || String($0.pid) == q }
        }
        let items: [Row]
        if group {
            let g = Dictionary(grouping: list, by: { $0.name.lowercased() })
            items = g.values.map { ps in
                Row(id: ps[0].name.lowercased(), name: ps[0].name, cpu: ps.reduce(0) { $0 + $1.cpu },
                    gpu: ps.contains { $0.gpu != nil } ? ps.reduce(0) { $0 + ($1.gpu ?? 0) } : nil,
                    mem: ps.reduce(0) { $0 + $1.mem }, count: ps.count, procs: ps.sorted { $0.cpu > $1.cpu })
            }
        } else {
            items = list.map { Row(id: String($0.pid), name: $0.name, cpu: $0.cpu, gpu: $0.gpu, mem: $0.mem, count: 1, procs: [$0]) }
        }
        return items.sorted { a, b in
            switch sort {
            case .cpu: return a.cpu > b.cpu
            case .gpu: return (a.gpu ?? -1) > (b.gpu ?? -1)
            case .mem: return a.mem > b.mem
            case .name: return a.name.lowercased() < b.name.lowercased()
            case .pid: return (a.procs.first?.pid ?? 0) < (b.procs.first?.pid ?? 0)
            }
        }
    }

    var body: some View {
        Page(title: app.t("tasks.title"), subtitle: app.t("tasks.count", session.procs.count)) {
            ConnBanner(session: session)
            if !session.perms.control {
                Text(app.t("tasks.noPerm")).font(.system(size: 13)).foregroundColor(app.p.warn)
            }
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass").foregroundColor(app.p.muted)
                TextField(app.t("tasks.search"), text: $query)
                    .textInputAutocapitalization(.never).autocorrectionDisabled(true).foregroundColor(app.p.text)
                    .accessibilityIdentifier("tasksSearch")
                if !query.isEmpty { Button(action: { query = "" }) { Image(systemName: "xmark.circle.fill").foregroundColor(app.p.muted) } }
            }
            .padding(12).background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(app.p.card))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(app.p.stroke, lineWidth: 1))

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(SortKey.allCases, id: \.self) { k in chip(app.t("tasks.sort.\(k.rawValue)"), on: sort == k) { sort = k } }
                    chip(app.t("tasks.group"), on: group, icon: "square.stack.3d.up") { group.toggle() }
                }
            }

            if session.procs.isEmpty {
                Text(session.conn == .online ? app.t("loading") : app.t("tasks.empty")).font(.system(size: 14)).foregroundColor(app.p.muted).padding(.top, 20)
            }
            LazyVStack(spacing: 8) {
                ForEach(rows) { r in
                    VStack(spacing: 6) {
                        procRow(r).onTapGesture {
                            app.tap()
                            if group && r.count > 1 { if expanded.contains(r.id) { expanded.remove(r.id) } else { expanded.insert(r.id) } }
                            else { selected = r.procs.first }
                        }
                        if group && r.count > 1 && expanded.contains(r.id) {
                            ForEach(r.procs) { p in
                                HStack {
                                    Text("PID " + String(p.pid)).font(.system(size: 12)).foregroundColor(app.p.muted)
                                    Spacer()
                                    Text(Fmt.pct(p.cpu, 1)).font(.system(size: 12)).foregroundColor(app.p.text)
                                    Text(Fmt.mb(p.mem)).font(.system(size: 12)).foregroundColor(app.p.muted).frame(width: 70, alignment: .trailing)
                                }
                                .padding(.horizontal, 12).padding(.vertical, 6).contentShape(Rectangle())
                                .onTapGesture { selected = p }
                            }
                        }
                    }
                }
            }
        }
        .onAppear { session.setWantProcs(true) }
        .onDisappear { session.setWantProcs(false) }
        .sheet(item: $selected) { p in ProcSheet(session: session, proc: p).environmentObject(app) }
    }

    private func chip(_ text: String, on: Bool, icon: String? = nil, action: @escaping () -> Void) -> some View {
        Button(action: { app.tap(); action() }) {
            HStack(spacing: 5) {
                if let i = icon { Image(systemName: i).font(.system(size: 11)) }
                Text(text).font(.system(size: 13, weight: .semibold))
            }
            .foregroundColor(on ? .white : app.p.muted)
            .padding(.horizontal, 14).padding(.vertical, 8)
            .background(Capsule().fill(on ? AnyShapeStyle(app.p.accent) : AnyShapeStyle(app.p.card)))
            .overlay(Capsule().stroke(on ? Color.clear : app.p.stroke, lineWidth: 1))
        }
    }

    private func procRow(_ r: Row) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(r.name).font(.system(size: 14, weight: .semibold)).foregroundColor(app.p.text).lineLimit(1)
                    if r.count > 1 { Pill(text: app.t("tasks.instances", r.count), color: app.p.a1) }
                }
                Text(r.count > 1 ? String(r.count) + " PID" : "PID " + String(r.procs.first?.pid ?? 0)).font(.system(size: 11)).foregroundColor(app.p.faint)
            }
            Spacer(minLength: 4)
            metric("CPU", Fmt.pct(r.cpu, 1), color: app.p.load(r.cpu * 2))
            if let g = r.gpu { metric("GPU", Fmt.pct(g, 1), color: app.p.a2) }
            metric("RAM", Fmt.mb(r.mem), color: app.p.muted)
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(app.p.card))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(app.p.stroke, lineWidth: 1))
        .contentShape(Rectangle())
    }

    private func metric(_ label: String, _ value: String, color: Color) -> some View {
        VStack(alignment: .trailing, spacing: 2) {
            Text(value).font(.system(size: 13, weight: .bold, design: .rounded)).foregroundColor(color).lineLimit(1).minimumScaleFactor(0.7)
            Text(label).font(.system(size: 9, weight: .medium)).foregroundColor(app.p.faint)
        }.frame(width: 58, alignment: .trailing)
    }
}

struct ProcSheet: View {
    @EnvironmentObject var app: AppModel
    @ObservedObject var session: PcSession
    let proc: Proc
    @State private var detail: ProcDetail? = nil
    @State private var confirmEnd = false
    @State private var confirmTree = false
    @State private var prio: String? = nil
    @Environment(\.dismiss) private var dismiss

    private let levels = ["idle", "belownormal", "normal", "abovenormal", "high"]

    var body: some View {
        ZStack {
            AppBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(proc.name).font(.system(size: 22, weight: .bold, design: .rounded)).foregroundColor(app.p.text)
                            Text("PID " + String(proc.pid)).font(.system(size: 13)).foregroundColor(app.p.muted)
                        }
                        Spacer()
                        Button(action: { dismiss() }) { Image(systemName: "xmark.circle.fill").font(.system(size: 26)).foregroundColor(app.p.muted) }
                    }
                    Card {
                        let d = detail
                        StatRow(label: "CPU", value: Fmt.pct(d?.cpu ?? proc.cpu, 1))
                        if let g = d?.gpu ?? proc.gpu { StatRow(label: "GPU", value: Fmt.pct(g, 1)) }
                        StatRow(label: "RAM", value: Fmt.mb(d?.mem ?? proc.mem))
                        if let v = d?.vram ?? proc.vram { StatRow(label: app.t("mon.vram"), value: Fmt.mb(v)) }
                        StatRow(label: app.t("tasks.threads"), value: "\(d?.thr ?? proc.thr)")
                        StatRow(label: app.t("tasks.parent"), value: "\(d?.ppid ?? proc.ppid)")
                        StatRow(label: app.t("tasks.started"), value: Fmt.date(d?.started ?? proc.started))
                        if let u = d?.user, !u.isEmpty { StatRow(label: app.t("tasks.user"), value: u) }
                        if let p = d?.path, !p.isEmpty { StatRow(label: app.t("tasks.path"), value: p) }
                    }
                    if session.perms.control {
                        Card {
                            Text(app.t("tasks.priority")).font(.system(size: 13, weight: .semibold)).foregroundColor(app.p.muted)
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(levels, id: \.self) { lv in
                                        let on = (prio ?? detail?.prio ?? proc.prio) == lv
                                        Button(action: { act("priority", level: lv) }) {
                                            Text(app.t("prio.\(lv)")).font(.system(size: 12, weight: .semibold)).foregroundColor(on ? app.p.text : app.p.muted)
                                                .padding(.horizontal, 12).padding(.vertical, 7)
                                                .background(Capsule().fill(on ? app.p.a1.opacity(0.28) : app.p.card))
                                                .overlay(Capsule().stroke(on ? app.p.a1 : app.p.stroke, lineWidth: 1))
                                        }
                                    }
                                }
                            }
                            HStack(spacing: 10) {
                                GhostButton(title: app.t("tasks.suspend"), icon: "pause.fill") { act("suspend") }
                                GhostButton(title: app.t("tasks.resume"), icon: "play.fill") { act("resume") }
                            }
                        }
                        VStack(spacing: 10) {
                            PrimaryButton(title: app.t("tasks.end"), icon: "xmark.octagon") { confirmEnd = true }
                            GhostButton(title: app.t("tasks.endTree"), icon: "list.bullet.indent", color: app.p.bad) { confirmTree = true }
                        }
                    }
                }
                .padding(16)
            }
        }
        .task { detail = try? await session.client.procDetail(proc.pid) }
        .alert(app.t("tasks.confirm", proc.name), isPresented: $confirmEnd) {
            Button(app.t("tasks.end"), role: .destructive) { kill(tree: false) }
            Button(app.t("cancel"), role: .cancel) {}
        } message: { Text(app.t("tasks.confirm.d")) }
        .alert(app.t("tasks.confirm", proc.name), isPresented: $confirmTree) {
            Button(app.t("tasks.endTree"), role: .destructive) { kill(tree: true) }
            Button(app.t("cancel"), role: .cancel) {}
        } message: { Text(app.t("tasks.confirm.d")) }
    }

    private func kill(tree: Bool) {
        Task {
            do { try await session.client.procAction(proc.pid, "kill", tree: tree); app.show(app.t("tasks.done")); dismiss() }
            catch { app.show(app.apiMessage(error), error: true) }
        }
    }

    private func act(_ action: String, level: String? = nil) {
        Task {
            do {
                try await session.client.procAction(proc.pid, action, level: level)
                app.show(app.t("tasks.done"))
                if let l = level { prio = l }
            } catch { app.show(app.apiMessage(error), error: true) }
        }
    }
}
