import SwiftUI

@main
struct MellowClockApp: App {
    @State private var model = AppModel.live()
    @AppStorage("onboardingDone") private var onboardingDone = false
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            AlarmListView(model: model)
                .overlay {
                    if !onboardingDone { OnboardingView(model: model) { onboardingDone = true } }
                }
                .preferredColorScheme(ThemeStore.shared.style.forcedScheme)
                // Runs the Reconciler on launch and every time the app comes to the foreground.
                .onChange(of: scenePhase, initial: true) { _, phase in
                    if phase == .active { Task { await model.reconcile() } }
                }
        }
    }
}
