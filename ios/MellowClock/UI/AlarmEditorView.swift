import SwiftUI

/// Add or edit one alarm (design file 35): time, repeat presets and day toggles, label, sound,
/// and Delete. Save applies the same-minute rule.
struct AlarmEditorView: View {
    let model: AppModel
    let isNew: Bool
    @State private var draft: MellowAlarm
    @State private var time: Date
    @State private var pickingSound = false
    @State private var message: String?
    @State private var confirmDelete = false
    @Environment(\.dismiss) private var dismiss

    init(model: AppModel, original: MellowAlarm, isNew: Bool) {
        self.model = model
        self.isNew = isNew
        _draft = State(initialValue: original)
        var c = DateComponents()
        c.hour = original.hour
        c.minute = original.minute
        _time = State(initialValue: Calendar.current.date(from: c) ?? .now)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    timeSection
                        .padding(.vertical, 12)
                        .mellowCard()
                    RepeatSection(days: $draft.repeatDays)
                        .padding(16)
                        .mellowCard()
                    VStack(spacing: 12) {
                        TextField("Label (optional)", text: labelBinding)
                            .padding(12)
                            .background(Palette.surfaceHighest, in: .rect(cornerRadius: 12))
                        soundRow
                    }
                    .padding(16)
                    .mellowCard()
                    if !isNew {
                        Button("Delete alarm", systemImage: "trash", role: .destructive) { confirmDelete = true }
                            .foregroundStyle(Palette.error)
                            .padding(.top, 16)
                    }
                }
                .padding(16)
            }
            .mellowScreen()
            .navigationTitle(isNew ? "New alarm" : "Edit alarm")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close", systemImage: "xmark") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save() }.buttonStyle(.borderedProminent).tint(Palette.primary)
                }
            }
        }
        .sheet(isPresented: $pickingSound) {
            SoundPickerView(library: model.library, selected: draft.soundId) { draft.soundId = $0 }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .confirmationDialog("Delete this alarm?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete alarm", role: .destructive) {
                Task {
                    _ = await model.deleteAlarm(draft.id)
                    dismiss()
                }
            }
        }
    }

    /// The phone's language and region, with a 1–12 hour clock.
    private static let twelveHourLocale: Locale = {
        var components = Locale.Components(locale: .current)
        components.hourCycle = .oneToTwelve
        return Locale(components: components)
    }()

    private var timeSection: some View {
        VStack(spacing: 12) {
            DatePicker("Time", selection: $time, displayedComponents: .hourAndMinute)
                .datePickerStyle(.wheel)
                .labelsHidden()
                // Always pick the time with AM/PM, even when the phone uses 24-hour time.
                .environment(\.locale, Self.twelveHourLocale)
            TimelineView(.everyMinute) { context in
                let c = Calendar.current.dateComponents([.hour, .minute], from: time)
                let next = AlarmRules.nextOccurrence(hour: c.hour ?? 0, minute: c.minute ?? 0, repeatDays: draft.repeatDays,
                                                     after: context.date, in: .current)
                Text("Alarm in \(AlarmText.until(next, from: context.date))\nStarts quietly, full volume after 24 seconds")
                    .multilineTextAlignment(.center)
                    .font(.bodyMedium)
                    .foregroundStyle(Palette.onSurfaceVariant)
            }
        }
        .frame(maxWidth: .infinity)
    }

    private var soundRow: some View {
        Button { pickingSound = true } label: {
            HStack(spacing: 16) {
                Image(systemName: "music.note")
                    .frame(width: 40, height: 40)
                    .background(Palette.surfaceHighest, in: .circle)
                VStack(alignment: .leading) {
                    Text("Sound").font(.titleMedium).foregroundStyle(Palette.onSurface)
                    Text(model.library.displayName(draft.soundId, imported: model.store.file.sounds) ?? draft.soundId)
                        .font(.bodyMedium)
                }
                Spacer()
                Image(systemName: "chevron.right")
            }
            .foregroundStyle(Palette.onSurfaceVariant)
            .frame(minHeight: 56)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }

    private var labelBinding: Binding<String> {
        Binding(get: { draft.label ?? "" },
                set: { draft.label = String($0.prefix(MellowAlarm.maxLabelLength)) })
    }

    private func save() {
        let c = Calendar.current.dateComponents([.hour, .minute], from: time)
        draft.hour = c.hour ?? draft.hour
        draft.minute = c.minute ?? draft.minute
        let toSave = draft
        Task {
            let result = await model.save(toSave)
            if let text = ActionMessage.text(result) { message = text } else { dismiss() }
        }
    }
}

private struct RepeatSection: View {
    @Binding var days: [Weekday]

    private static let presets: [(String, Set<Weekday>)] = [
        ("Once", []), ("Weekdays", [.mon, .tue, .wed, .thu, .fri]), ("Weekends", [.sat, .sun]), ("Every day", Set(Weekday.allCases)),
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Repeat").font(.labelLarge).foregroundStyle(Palette.onSurfaceVariant)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Self.presets, id: \.0) { name, set in
                        let selected = Set(days) == set
                        Button { days = set.sorted() } label: {
                            Label(name, systemImage: "checkmark")
                                .labelStyle(SelectedChipLabel(selected: selected))
                                .font(.labelLarge)
                                .padding(.horizontal, 12)
                                .frame(height: 32)
                                    .background(selected ? Palette.secondaryContainer : .clear, in: .capsule)
                                .overlay { Capsule().stroke(selected ? .clear : Palette.outline) }
                                .foregroundStyle(selected ? Palette.onSecondaryContainer : Palette.onSurfaceVariant)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(selected ? .isSelected : [])
                    }
                }
            }
            HStack {
                ForEach(Weekday.allCases, id: \.self) { day in
                    let on = days.contains(day)
                    Button {
                        if on { days.removeAll { $0 == day } } else { days = (days + [day]).sorted() }
                    } label: {
                        Text(day.letter)
                            .font(.labelLarge)
                            .frame(width: 44, height: 44)
                            .background(on ? Palette.secondaryContainer : .clear, in: .circle)
                            .overlay { Circle().stroke(on ? .clear : Palette.outline) }
                            .foregroundStyle(on ? Palette.onSecondaryContainer : Palette.onSurfaceVariant)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(day.fullName)
                    .accessibilityAddTraits(on ? .isSelected : [])
                    if day != .sun { Spacer(minLength: 0) }
                }
            }
        }
    }
}

private struct SelectedChipLabel: LabelStyle {
    let selected: Bool
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 4) {
            if selected { configuration.icon.font(.system(size: 14, weight: .semibold)) }
            configuration.title
        }
    }
}
