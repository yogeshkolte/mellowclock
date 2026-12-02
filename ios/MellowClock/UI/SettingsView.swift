import SwiftUI

/// Settings (design file 37): the AlarmKit permission with a link to system Settings, the
/// colour theme and the diagnostics export.
struct SettingsView: View {
    let model: AppModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Alarms") {
                    LabeledContent("Permission", value: permissionText)
                    if model.reconciler.status.authorization != .authorized {
                        Button("Open Settings") {
                            if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                        }
                    }
                    Text("Alarms start quietly and reach full volume after 24 seconds. The ringer volume sets how loud the end is.")
                        .font(.bodyMedium)
                        .foregroundStyle(Palette.onSurfaceVariant)
                }
                Section("Look") {
                    NavigationLink {
                        ThemePickerView(library: model.library)
                    } label: {
                        LabeledContent("Theme", value: ThemeStore.shared.theme.name)
                    }
                }
                Section {
                    ShareLink("Export diagnostics", item: model.log.url)
                } footer: {
                    Text("A list of recent alarm events, saved only on this iPhone. Nothing is sent unless you share it.")
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
    }

    private var permissionText: String {
        switch model.reconciler.status.authorization {
        case .authorized: "Allowed"
        case .denied: "Not allowed"
        case .notDetermined: "Not asked yet"
        }
    }
}
