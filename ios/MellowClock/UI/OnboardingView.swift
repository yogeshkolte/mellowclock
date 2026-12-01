import SwiftUI

/// First run (design file 37): explains the quiet start and the volume, asks for AlarmKit
/// permission, and offers a test alarm in about a minute.
struct OnboardingView: View {
    let model: AppModel
    let onDone: () -> Void
    @State private var testAt: Date?
    @State private var testFailed = false
    @State private var asked = false

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "sun.horizon").font(.title2).foregroundStyle(Palette.tertiary)
            Text("Wake up quietly").font(.system(size: 24))
            VStack(alignment: .leading, spacing: 12) {
                Text("Each alarm starts very quietly at the time you set and reaches full volume after 24 seconds.")
                Text("Your phone's ringer volume sets how loud the end is. Turn it up if you sleep deeply.")
                Text("MellowClock needs permission to ring alarms and show them on the lock screen.")
                if let testAt {
                    Text("Test alarm set for \(testAt.formatted(date: .omitted, time: .shortened)). Lock your phone and wait.")
                        .foregroundStyle(Palette.tertiary)
                }
                if testFailed {
                    Text("The test alarm couldn't be set. Allow alarms first.").foregroundStyle(Palette.error)
                }
            }
            .font(.bodyMedium)
            .foregroundStyle(Palette.onSurfaceVariant)
            HStack(spacing: 8) {
                Spacer()
                Button("Test in 1 minute") {
                    Task {
                        if await model.scheduler.authorization() != .authorized { _ = await model.requestAuthorization() }
                        testAt = await model.scheduleTestAlarm()
                        testFailed = testAt == nil
                    }
                }
                .foregroundStyle(Palette.primary)
                Button(asked ? "Done" : "Allow alarms") {
                    if asked { onDone(); return }
                    Task {
                        _ = await model.requestAuthorization()
                        asked = true
                        if testAt == nil { onDone() }
                    }
                }
                .buttonStyle(.borderedProminent)
                .tint(Palette.primary)
                .foregroundStyle(Palette.onPrimary)
            }
            .font(.labelLarge)
        }
        .padding(24)
        .background(Palette.surfaceHigh, in: .rect(cornerRadius: 28))
        .padding(24)
        .frame(maxHeight: .infinity)
        .background(Color.black.opacity(0.32))
    }
}
