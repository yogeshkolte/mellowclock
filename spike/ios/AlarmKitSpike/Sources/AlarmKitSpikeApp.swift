import AlarmKit
import SwiftUI

@main
struct AlarmKitSpikeApp: App {
    @State private var model = SpikeModel()
    var body: some Scene {
        WindowGroup { SpikeView(model: model) }
    }
}

struct SpikeView: View {
    @Bindable var model: SpikeModel
    @State private var sound = "fade_29_5s.wav"
    @State private var location = SoundLocation.bundleRoot
    @State private var damage = FileDamage.delete
    @State private var protection = Protection.untilFirstAuth
    @State private var time = Date().addingTimeInterval(120)
    @State private var weekly = false

    var body: some View {
        NavigationStack {
            Form {
                Section("AlarmKit") {
                    LabeledContent("Authorization", value: model.authorization)
                    Button("Request authorization") { Task { await model.requestAuthorization() } }
                }

                Section("Sound (Q1, Q5)") {
                    Picker("File", selection: $sound) {
                        ForEach(model.soundNames, id: \.self) { Text($0).tag($0) }
                    }
                    Picker("Copy", selection: $location) {
                        ForEach(SoundLocation.allCases) { Text($0.rawValue).tag($0) }
                    }
                    Button("Ring at next minute") {
                        let (d, h, m) = model.nextMinute()
                        Task { await model.schedule(sound: sound, location: location, hour: h, minute: m, weekly: false, expected: d) }
                    }
                    Button("Ring in about 6 minutes (restart test)") {
                        let (d, h, m) = model.nextMinute(lead: 330)
                        Task { await model.schedule(sound: sound, location: location, hour: h, minute: m, weekly: false, expected: d) }
                    }
                    if !model.lastAction.isEmpty {
                        Text(model.lastAction).font(.footnote).foregroundStyle(.secondary)
                    }
                }

                Section("Damage the Library/Sounds copy (Q2)") {
                    Picker("Action", selection: $damage) {
                        ForEach(FileDamage.allCases) { Text($0.rawValue).tag($0) }
                    }
                    Button("Apply to \(sound)") { model.damage(sound, damage) }
                    Button("Reset all Library/Sounds copies") { model.resetLibrarySounds() }
                }

                Section("File protection (Q4)") {
                    Picker("Protection", selection: $protection) {
                        ForEach(Protection.allCases) { Text($0.rawValue).tag($0) }
                    }
                    Button("Set on all Library/Sounds copies") { model.setProtection(protection) }
                }

                Section("Clock time (Q6, Q7)") {
                    DatePicker("Time", selection: $time, displayedComponents: .hourAndMinute)
                    Toggle("Repeat every day (weekly)", isOn: $weekly)
                    Button("Schedule at this time") {
                        model.record("tap: Schedule at this time")
                        let c = Calendar.current.dateComponents([.hour, .minute], from: time)
                        Task { await model.schedule(sound: sound, location: location, hour: c.hour ?? 7, minute: c.minute ?? 0, weekly: weekly, expected: nil) }
                    }
                    if !model.lastAction.isEmpty {
                        Text(model.lastAction).font(.footnote).foregroundStyle(.secondary)
                    }
                }

                Section("Scheduled (\(model.alarms.count))") {
                    ForEach(model.alarms) { Text(model.describe($0)).font(.footnote.monospaced()) }
                    Button("Refresh") { model.refresh() }
                    Button("Cancel all", role: .destructive) { model.cancelAll() }
                }

                Section("Log") {
                    ShareLink("Share log file", item: model.logFile)
                    Button("Clear log", role: .destructive) { model.clearLog() }
                    ForEach(Array(model.log.suffix(80).reversed().enumerated()), id: \.offset) { _, line in
                        Text(line).font(.caption2.monospaced())
                    }
                }
            }
            .navigationTitle("AlarmKit Spike")
        }
    }
}
