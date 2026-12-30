import ActivityKit
import Foundation
import os
import UserNotifications

/// The notification sent when Whereday is swiped away in the App Switcher while it's recording.
///
/// Force-quitting stops location updates, and iOS doesn't reliably relaunch the app afterwards, so the day
/// stays blank until it's opened again. iOS calls `applicationWillTerminate` for that swipe only while the app
/// is running; recording keeps it running in the background. An app that is suspended (the GPS is resting with
/// "Save battery when still"), crashes or is ended by iOS gets no callback, so no alert is sent then.
enum TrackingClosedAlert {
    static let requestIdentifier = "com.bontecou.isome.tracking-closed"
    static let enabledKey = "trackingClosedAlert.enabled"

    /// The unified log, not `LogManager`: the process is ending, so nothing may hop to the main actor.
    private static let logger = Logger(subsystem: "com.bontecou.isome", category: "tracking-closed")

    /// iOS drops requests that are still being handed over when the process ends, so termination waits this
    /// long at most. The system allows about five seconds in total.
    private static let handoverTimeout: TimeInterval = 2

    static func isEnabled(defaults: UserDefaults = .standard) -> Bool {
        defaults.object(forKey: enabledKey) == nil ? true : defaults.bool(forKey: enabledKey)
    }

    static func shouldSend(isRecording: Bool, defaults: UserDefaults = .standard) -> Bool {
        isRecording && isEnabled(defaults: defaults)
    }

    /// Starting to record is when the alert starts to matter, so that's when notifications are asked for; iOS
    /// shows its alert only once. Starts from Siri, Shortcuts or Apple Watch can happen in the background,
    /// where nobody would see why it's asking.
    static func shouldAskPermission(isAppActive: Bool, defaults: UserDefaults = .standard) -> Bool {
        isAppActive && isEnabled(defaults: defaults)
    }

    static func makeRequest() -> UNNotificationRequest {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Whereday stopped recording")
        content.body = String(localized: "The app was closed, so your day isn’t being recorded. Tap to open it and keep going.")
        content.sound = .default
        content.threadIdentifier = requestIdentifier
        // A short delay lets the system deliver it after this process is gone.
        return UNNotificationRequest(identifier: requestIdentifier, content: content,
                                     trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false))
    }

    /// Call from `applicationWillTerminate`. Blocks briefly, until iOS has the request
    /// and the Live Activity, which would otherwise keep saying it's recording, is gone.
    static func appWillTerminate(isRecording: Bool, defaults: UserDefaults = .standard,
                                 center: UNUserNotificationCenter = .current()) {
        guard isRecording else { return }
        let group = DispatchGroup()
        if shouldSend(isRecording: isRecording, defaults: defaults) {
            group.enter()
            center.add(makeRequest()) { error in
                if let error { logger.error("Closed alert not scheduled: \(error.localizedDescription, privacy: .public)") }
                group.leave()
            }
        }
        group.enter()
        Task.detached {
            for activity in Activity<LocationActivityAttributes>.activities {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
            group.leave()
        }
        _ = group.wait(timeout: .now() + handoverTimeout)
    }

    /// Recording resumed or the app is open: the alert no longer applies.
    static func clear(center: UNUserNotificationCenter = .current()) {
        center.removePendingNotificationRequests(withIdentifiers: [requestIdentifier])
        center.removeDeliveredNotifications(withIdentifiers: [requestIdentifier])
    }
}
