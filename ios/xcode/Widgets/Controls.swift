import AppIntents
import SwiftUI
import WidgetKit

// Lifora's buttons for the Control Center, the lock screen and the Action button (iOS 18): the same as Android's in Quick Settings (tile/Tiles.kt).

@available(iOS 18.0, *)
private func opens(_ link: String, _ kind: String, _ name: LocalizedStringResource, _ about: LocalizedStringResource, _ image: String) -> some ControlWidgetConfiguration {
    StaticControlConfiguration(kind: "com.lifora.app.\(kind)") {
        ControlWidgetButton(action: OpenLiforaIntent(link)) { Label { Text(name) } icon: { Image(systemName: image) } }
    }
    .displayName(name).description(about)
}

@available(iOS 18.0, *)
struct AddControl: ControlWidget {
    var body: some ControlWidgetConfiguration { opens("action=quick", "add", "Add to Lifora", "Tasks, expenses, bills and more.", "plus") }
}

@available(iOS 18.0, *)
struct VoiceControl: ControlWidget {
    var body: some ControlWidgetConfiguration { opens("action=quick&voice=1", "voice", "Speak to Lifora", "Say it, and Lifora adds it.", "mic") }
}

@available(iOS 18.0, *)
struct ExpenseControl: ControlWidget {
    var body: some ControlWidgetConfiguration { opens("action=expense", "expense", "Add expense", "Write down what you spent.", "creditcard") }
}

@available(iOS 18.0, *)
struct TaskControl: ControlWidget {
    var body: some ControlWidgetConfiguration { opens("action=task", "task", "New task", "Note something to do.", "checkmark.circle") }
}

@available(iOS 18.0, *)
struct TodayControl: ControlWidget {
    var body: some ControlWidgetConfiguration { opens("tab=home", "today", "Today", "Opens what matters today.", "sun.max") }
}

/// Starts and pauses the timer without opening Lifora. The Dynamic Island and the lock screen show it running.
@available(iOS 18.0, *)
struct FocusControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.lifora.app.focus") {
            ControlWidgetButton(action: FocusButtonIntent(end: false)) { Label("Focus timer", systemImage: "timer") }
        }
        .displayName("Focus timer").description("Starts and pauses it.")
    }
}
