import CoreLocation
import SwiftUI
import UIKit

/// What the app asks after the Recording widget's Start or Stop.
enum RecordingConfirmation: Equatable {
    case start, stop
    /// Recording already is what the widget asked for (its timeline can lag behind).
    case alreadyRecording, alreadyStopped
    /// Starting can't work until location is allowed in iPhone Settings.
    case locationOff

    /// Without access to a plan, Start is still offered: confirming it shows the plans, like Start on the map.
    init(action: RecordingLinkAction, state: LocationManager.RecordingState, canTrack: Bool,
         authorization: CLAuthorizationStatus) {
        switch action {
        // An interrupted recording can still be ended, or it would resume once location is allowed again.
        case .stop: self = state == .stopped ? .alreadyStopped : .stop
        case .start where state == .recording: self = .alreadyRecording
        case .start:
            let isOff = authorization == .denied || authorization == .restricted
            self = canTrack && isOff ? .locationOff : .start
        }
    }

    @MainActor
    init(action: RecordingLinkAction, manager: LocationManager, canTrack: Bool) {
        self.init(action: action, state: manager.recordingState, canTrack: canTrack,
                  authorization: manager.authorizationStatus)
    }

    var title: String {
        switch self {
        case .start: String(localized: "Start recording?")
        case .stop: String(localized: "Stop recording?")
        case .alreadyRecording: String(localized: "Recording is already active")
        case .alreadyStopped: String(localized: "Recording is stopped")
        case .locationOff: String(localized: "Whereday can’t record today.")
        }
    }

    var message: String {
        switch self {
        case .start: String(localized: "Whereday will save your location while recording, including with the screen off. You can stop at any time.")
        case .stop: String(localized: "End the current recording and keep its saved history.")
        case .alreadyRecording, .alreadyStopped: String(localized: "Open the map to check your journal.")
        case .locationOff: String(localized: "Location access is off. Turn it on in iPhone Settings → Whereday → Location.")
        }
    }
}

/// A Recording widget tap (`whereday://recording/start` or `/stop`). Held until the main screen can ask.
@MainActor
final class RecordingConfirmationRequest: ObservableObject {
    static let shared = RecordingConfirmationRequest()
    @Published private(set) var pending: RecordingLinkAction?

    func open(_ action: RecordingLinkAction) { pending = action }
    func consume() { pending = nil }
}

/// Asks the pending Recording widget question and carries out the answer.
struct RecordingConfirmationPresenter: ViewModifier {
    let viewModel: LocationViewModel
    /// Called before recording starts or stops, to bring the map forward.
    let onConfirm: () -> Void
    @ObservedObject private var request = RecordingConfirmationRequest.shared
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    private struct Trigger: Equatable {
        let action: RecordingLinkAction?
        let isActive: Bool
    }

    func body(content: Content) -> some View {
        content.task(id: Trigger(action: request.pending, isActive: scenePhase == .active)) {
            guard let action = request.pending, scenePhase == .active else { return }
            // UIKit hides an alert shown while a system prompt is still closing (Safari's "Open in Whereday?").
            try? await Task.sleep(for: .milliseconds(500))
            guard !Task.isCancelled else { return }
            request.consume()
            ask(action)
        }
    }

    private func ask(_ action: RecordingLinkAction) {
        let manager = viewModel.locationManager
        let confirmation = RecordingConfirmation(action: action, manager: manager, canTrack: StoreManager.shared.canTrack)
        typealias Choice = RecordingAlertWindow.Choice
        let cancel = Choice(title: String(localized: "Cancel"), style: .cancel)
        let choices: [Choice] = switch confirmation {
        case .start:
            [cancel, Choice(title: String(localized: "Start recording"), isPreferred: true) {
                // Something else may have started it while the question was open.
                guard manager.recordingState != .recording else { return }
                onConfirm()
                viewModel.startTracking()
            }]
        case .stop:
            [cancel, Choice(title: String(localized: "Stop recording"), style: .destructive) {
                guard manager.recordingState != .stopped else { return }
                onConfirm()
                viewModel.stopTracking()
            }]
        case .alreadyRecording, .alreadyStopped:
            [Choice(title: String(localized: "Done"), style: .cancel)]
        case .locationOff:
            [cancel, Choice(title: String(localized: "Open iPhone Settings"), isPreferred: true) {
                if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
            }]
        }
        RecordingAlertWindow.show(title: confirmation.title, message: confirmation.message, choices: choices)
    }
}

/// Shows the question in a window of its own: a SwiftUI alert would wait behind any open sheet. This one goes
/// on top and leaves the sheet, and anything typed in it, as it is.
@MainActor
private final class RecordingAlertWindow: UIWindow {
    struct Choice {
        let title: String
        var style: UIAlertAction.Style = .default
        var isPreferred = false
        var perform: () -> Void = {}
    }

    private static var current: RecordingAlertWindow?

    static func show(title: String, message: String, choices: [Choice]) {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard let scene = scenes.first(where: { $0.activationState == .foregroundActive })
            ?? scenes.first(where: { $0.activationState == .foregroundInactive }) else { return }
        // A second widget tap replaces the question on screen.
        current?.close()
        let window = RecordingAlertWindow(windowScene: scene)
        window.rootViewController = UIViewController()
        window.windowLevel = .alert
        // Follows the appearance picked in Settings.
        window.overrideUserInterfaceStyle = scene.keyWindow?.overrideUserInterfaceStyle ?? .unspecified

        let alert = UIAlertController(title: title, message: message, preferredStyle: .alert)
        for choice in choices {
            let action = UIAlertAction(title: choice.title, style: choice.style) { [weak window] _ in
                // Every way out of an alert is one of its buttons.
                window?.close()
                choice.perform()
            }
            alert.addAction(action)
            if choice.isPreferred { alert.preferredAction = action }
        }
        current = window
        window.makeKeyAndVisible()
        window.rootViewController?.present(alert, animated: true)
    }

    private func close() {
        isHidden = true
        if Self.current === self { Self.current = nil }
    }
}
