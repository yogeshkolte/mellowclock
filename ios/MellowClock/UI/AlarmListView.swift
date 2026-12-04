import SwiftUI

/// The alarm list (design file 34): cards with a switch, error strips for blocked alarms,
/// banners for missing authorization and failed scheduling, and the add button. Swipe a card
/// left, or press and hold it, to delete it (with a confirmation).
struct AlarmListView: View {
    let model: AppModel
    @State private var editing: MellowAlarm?
    @State private var pickingSoundFor: MellowAlarm?
    @State private var message: String?
    @State private var showSettings = false
    @State private var deleting: MellowAlarm?
    @State private var dismissedSoundBack: Set<UUID> = []

    var body: some View {
        NavigationStack {
            // A List (not a ScrollView) so cards get swipe actions; styled to look like plain cards.
            List {
                Group {
                    NextAlarmLine(alarms: model.alarms)
                        .padding(.bottom, 8)
                    Banners(status: model.reconciler.status, alarms: model.alarms) {
                        Task { _ = await model.requestAuthorization() }
                    }
                    if model.alarms.isEmpty {
                        EmptyState()
                    }
                    ForEach(model.alarms) { alarm in
                        AlarmCard(alarm: alarm,
                                  soundName: model.library.displayName(alarm.soundId, imported: model.store.file.sounds) ?? alarm.soundId,
                                  onTap: { open(alarm) },
                                  onToggle: { on in toggle(alarm, on: on) })
                            // Swipe left or press and hold for Delete; VoiceOver offers it as an action.
                            .swipeActions(edge: .trailing) {
                                Button("Delete", systemImage: "trash") { deleting = alarm }
                                    .tint(Palette.error)
                            }
                            .contentShape(.contextMenuPreview, .rect(cornerRadius: ThemeStore.shared.style.cornerRadius))
                            .contextMenu {
                                Button("Delete alarm", systemImage: "trash", role: .destructive) { deleting = alarm }
                            }
                            .accessibilityAction(named: "Delete alarm") { deleting = alarm }
                    }
                }
                .listRowBackground(Color.clear)
                .listRowSeparator(.hidden)
                // Room between cards for the clay shadows.
                .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .contentMargins(.bottom, 96, for: .scrollContent)
            .mellowScreen()
            .navigationTitle("Alarms")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Settings", systemImage: "gearshape") { showSettings = true }
                }
            }
            .overlay(alignment: .bottomTrailing) { addButton }
        }
        .sheet(item: $editing) { alarm in
            AlarmEditorView(model: model, original: alarm, isNew: model.store.alarm(alarm.id) == nil)
        }
        .sheet(item: $pickingSoundFor) { alarm in
            SoundPickerView(library: model.library, selected: alarm.soundId) { soundId in
                var a = alarm
                a.soundId = soundId
                Task { show(await model.save(a)) }
            }
        }
        .sheet(isPresented: $showSettings) { SettingsView(model: model) }
        .alert("Sound available again. Turn alarm on?", isPresented: soundBackBinding, presenting: soundBackAlarm) { alarm in
            Button("Turn on") {
                dismissedSoundBack.insert(alarm.id)
                Task { show(await model.turnOnAfterSoundBack(alarm.id)) }
            }
            Button("Not now", role: .cancel) { dismissedSoundBack.insert(alarm.id) }
        }
        .confirmationDialog("Delete this alarm?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
                            titleVisibility: .visible, presenting: deleting) { alarm in
            Button("Delete alarm", role: .destructive) { Task { show(await model.deleteAlarm(alarm.id)) } }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private var addButton: some View {
        Button {
            // At 50 alarms the button looks disabled and explains why when tapped.
            if model.canAddAlarm {
                editing = MellowAlarm.new(hour: 7, minute: 0, soundId: SoundLibrary.defaultSoundId, now: .now)
            } else {
                message = "You can have up to 50 alarms."
            }
        } label: {
            Image(systemName: "plus")
                .font(.title2)
                .frame(width: 56, height: 56)
                .mellowCard(fill: Palette.primaryContainer, highlighted: true, cornerRadius: 18)
                .foregroundStyle(Palette.onPrimaryContainer)
        }
        .accessibilityLabel("Add alarm")
        .opacity(model.canAddAlarm ? 1 : 0.38)
        .padding(.trailing, 16)
        .padding(.bottom, 32)
    }

    /// Asked once per alarm while the app runs; the alarm card still lets the person turn it on.
    private var soundBackAlarm: MellowAlarm? {
        model.alarms.first { model.reconciler.status.soundBack.contains($0.id) && !dismissedSoundBack.contains($0.id) }
    }

    private var soundBackBinding: Binding<Bool> {
        Binding(get: { soundBackAlarm != nil && editing == nil && pickingSoundFor == nil && message == nil },
                set: { if !$0, let a = soundBackAlarm { dismissedSoundBack.insert(a.id) } })
    }

    private func open(_ alarm: MellowAlarm) {
        // A blocked alarm opens the Sound sheet (state table: blocked → armed by picking a sound).
        if case .blocked = alarm.state { pickingSoundFor = alarm } else { editing = alarm }
    }

    private func toggle(_ alarm: MellowAlarm, on: Bool) {
        if case .blocked = alarm.state {
            pickingSoundFor = alarm
            return
        }
        Task { show(await model.setArmed(alarm.id, on: on)) }
    }

    private func show(_ result: AppModel.ActionResult) {
        message = ActionMessage.text(result)
    }
}

enum ActionMessage {
    static func text(_ r: AppModel.ActionResult) -> String? {
        switch r {
        case .done: nil
        case .conflict(let other):
            "Another alarm (\(other.displayLabel)) already rings at this time on the same day."
        case .limitReached: "You can have up to 50 alarms."
        case .invalid: "This alarm can't be saved."
        case .saveFailed: "MellowClock couldn't save your alarms. Try again."
        }
    }
}

private struct NextAlarmLine: View {
    let alarms: [MellowAlarm]

    var body: some View {
        TimelineView(.everyMinute) { context in
            if let next = alarms.filter({ $0.state == .armed }).compactMap(\.nextFireAt).filter({ $0 > context.date }).min() {
                Text("Next alarm in \(AlarmText.until(next, from: context.date)) · \(next.formatted(.dateTime.weekday(.abbreviated))) \(AlarmText.clock(next))")
                    .font(.bodyMedium)
                    .foregroundStyle(Palette.onSurfaceVariant)
            }
        }
    }
}

private struct Banners: View {
    let status: Reconciler.Status
    let alarms: [MellowAlarm]
    let allow: () -> Void

    var body: some View {
        if status.authorization == .denied {
            Banner(text: "Alarms can't ring: allow alarms for MellowClock in Settings", icon: "exclamationmark.circle") {
                if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
            }
        } else if status.authorizationKnown, status.authorization == .notDetermined, alarms.contains(where: { $0.state == .armed }) {
            // For example after restoring to a new iPhone: the alarms are on, but AlarmKit hasn't
            // been allowed on this phone yet, so none of them would ring.
            Banner(text: "Alarms can't ring yet: tap to allow alarms for MellowClock", icon: "exclamationmark.circle", action: allow)
        }
        ForEach(alarms.filter { status.scheduleFailures.contains($0.id) }) { alarm in
            Banner(text: "\(alarm.displayLabel) alarm could not be set. MellowClock will try again.", icon: "exclamationmark.circle", action: nil)
        }
        ForEach(alarms.filter { $0.state.blockedReason != nil }) { alarm in
            Banner(text: blockedBanner(alarm), icon: "exclamationmark.circle", action: nil)
        }
        if status.aborted != nil {
            Banner(text: "MellowClock couldn't read your alarms. Nothing was changed.", icon: "exclamationmark.triangle", action: nil)
        }
    }

    private func blockedBanner(_ a: MellowAlarm) -> String {
        let name = a.blockedSoundName ?? a.soundId
        return a.state.blockedReason == .deleted
            ? "\(a.displayLabel) alarm is off: its sound '\(name)' was deleted. Choose another sound."
            : "\(a.displayLabel) alarm is off: its sound '\(name)' can't be found. Choose another sound."
    }
}

private struct Banner: View {
    let text: String
    let icon: String
    let action: (() -> Void)?

    var body: some View {
        let content = HStack(alignment: .top, spacing: 8) {
            Image(systemName: icon)
            Text(text).frame(maxWidth: .infinity, alignment: .leading)
        }
        .font(.bodyMedium)
        .foregroundStyle(Palette.onErrorContainer)
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Palette.errorContainer, in: .rect(cornerRadius: 12))
        if let action {
            Button(action: action) { content }.buttonStyle(.plain)
        } else {
            content
        }
    }
}

private struct EmptyState: View {
    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: "alarm").font(.system(size: 48, weight: .light))
            Text("No alarms yet")
        }
        .foregroundStyle(Palette.onSurfaceVariant)
        .frame(maxWidth: .infinity)
        .padding(.top, 160)
    }
}

private struct AlarmCard: View {
    let alarm: MellowAlarm
    let soundName: String
    let onTap: () -> Void
    let onToggle: @MainActor (Bool) -> Void

    var body: some View {
        let on = alarm.state == .armed
        let blocked = alarm.state.blockedReason != nil
        let (time, period) = AlarmText.time(hour: alarm.hour, minute: alarm.minute)
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Button(action: onTap) {
                    HStack(alignment: .firstTextBaseline, spacing: 4) {
                        Text(time).font(.clockCard)
                        if let period { Text(period).font(.system(size: 16)) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .foregroundStyle(on || blocked ? Palette.onSurface : Palette.onSurfaceVariant.opacity(0.75))
                }
                .buttonStyle(.plain)
                Toggle(isOn: Binding(get: { on }, set: { onToggle($0) })) { EmptyView() }
                    .labelsHidden()
                    .tint(Palette.primary)
                    .opacity(blocked ? 0.38 : 1)
                    .accessibilityLabel("\(time) \(period ?? "") alarm")
            }
            Button(action: onTap) {
                let days = Text(AlarmText.repeatSummary(alarm.repeatDays)).foregroundStyle(on ? Palette.secondary : Palette.onSurfaceVariant)
                Text("\(days)\(alarm.label.map { " · \($0)" } ?? "") · \(soundName)")
                    .font(.bodyMedium)
                    .foregroundStyle(Palette.onSurfaceVariant)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .buttonStyle(.plain)
            if let reason = alarm.state.blockedReason {
                Button(action: onTap) {
                    HStack(alignment: .top, spacing: 8) {
                        Image(systemName: "exclamationmark.circle")
                        Text(reason == .deleted
                             ? "Off: sound '\(alarm.blockedSoundName ?? soundName)' was deleted."
                             : "Off: sound '\(alarm.blockedSoundName ?? soundName)' can't be found.")
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .font(.bodyMedium)
                    .foregroundStyle(Palette.onErrorContainer)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(Palette.errorContainer, in: .rect(cornerRadius: 12))
                }
                .buttonStyle(.plain)
                .padding(.top, 4)
            }
        }
        .padding(16)
        .mellowCard(highlighted: on)
    }
}
