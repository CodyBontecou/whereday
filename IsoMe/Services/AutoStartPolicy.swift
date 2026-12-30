import Foundation

/// What caused a tracking session to start. Persisted with the session so logs and
/// diagnostics can explain why recording began.
enum TrackingStartSource: String, Codable, CaseIterable, Sendable {
    case manual
    case shortcut
    case smartMotion
    case carPlayShortcut
    case workoutShortcut
    case significantLocationChange
    case visitDeparture

    /// Sources that started without the user pressing Start in the app.
    var isAutomatic: Bool { self != .manual }
}

/// Normalized activity classes, independent of CoreMotion.
enum AutoStartActivity: String, Codable, CaseIterable, Sendable {
    case automotive, walking, running, cycling, stationary, unknown
}

/// User-chosen Smart Start settings. Everything is off or conservative by default.
struct AutoStartSettings: Equatable, Sendable {
    var smartStartEnabled = false
    var driving = true
    var walkingRunning = true
    var cycling = true
    /// Lowest activity confidence (0...1) accepted to start.
    var minimumConfidence = 0.75
    /// Distance moved since the signal began before starting (metres).
    var minimumMovementMeters = 200.0
    /// Seconds to wait after a manual stop before auto-starting again.
    var manualStopCooldown: TimeInterval = 30 * 60
    /// Seconds to wait between automatic starts.
    var autoStartCooldown: TimeInterval = 10 * 60
    /// Stop an auto-started session once stationary this long. Nil disables auto-stop.
    var stationaryStopAfter: TimeInterval?

    func allows(_ activity: AutoStartActivity) -> Bool {
        switch activity {
        case .automotive: return driving
        case .walking, .running: return walkingRunning
        case .cycling: return cycling
        case .stationary, .unknown: return false
        }
    }
}

struct AutoStartPermissions: Equatable, Sendable {
    var hasAlwaysLocation: Bool
    var motionAuthorized: Bool
    var canTrack: Bool = true
}

struct AutoStartSignal: Equatable, Sendable {
    var activity: AutoStartActivity
    var confidence: Double
    var movementMeters: Double
    /// How long the activity has persisted (seconds).
    var duration: TimeInterval = 0
    var source: TrackingStartSource = .smartMotion
}

struct AutoStartState: Equatable, Sendable {
    var isTracking: Bool
    var trackingStartSource: TrackingStartSource?
    var lastManualStopAt: Date?
    var lastAutoStartAt: Date?
}

enum AutoStartSuppression: String, Sendable {
    case disabled, missingAlwaysLocation, missingMotion, notAllowedToTrack
    case activityNotEnabled, lowConfidence, insufficientMovement
    case manualStopCooldown, autoStartCooldown
}

enum AutoStartDecision: Equatable, Sendable {
    case start(TrackingStartSource, reason: String)
    case stop(reason: String)
    case suppress(AutoStartSuppression)
    case noop(reason: String)

    /// Short text for the log viewer; contains no coordinates.
    var logDescription: String {
        switch self {
        case .start(let s, let r): return "start(\(s.rawValue)): \(r)"
        case .stop(let r): return "stop: \(r)"
        case .suppress(let s): return "suppress: \(s.rawValue)"
        case .noop(let r): return "noop: \(r)"
        }
    }
}

/// Pure decision logic for Smart Start. It never touches Apple frameworks or the clock.
enum AutoStartPolicy {
    static func evaluate(
        settings: AutoStartSettings,
        permissions: AutoStartPermissions,
        signal: AutoStartSignal,
        state: AutoStartState,
        now: Date
    ) -> AutoStartDecision {
        guard settings.smartStartEnabled else { return .suppress(.disabled) }

        if state.isTracking {
            return evaluateStop(settings: settings, signal: signal, state: state)
        }

        guard permissions.hasAlwaysLocation else { return .suppress(.missingAlwaysLocation) }
        guard permissions.canTrack else { return .suppress(.notAllowedToTrack) }
        // Location-only wake signals don't need Motion; motion-sourced ones do.
        if signal.source == .smartMotion, !permissions.motionAuthorized {
            return .suppress(.missingMotion)
        }
        guard settings.allows(signal.activity) else { return .suppress(.activityNotEnabled) }
        guard signal.confidence >= settings.minimumConfidence else { return .suppress(.lowConfidence) }
        guard signal.movementMeters >= settings.minimumMovementMeters else {
            return .suppress(.insufficientMovement)
        }
        if let stop = state.lastManualStopAt, now.timeIntervalSince(stop) < settings.manualStopCooldown {
            return .suppress(.manualStopCooldown)
        }
        if let auto = state.lastAutoStartAt, now.timeIntervalSince(auto) < settings.autoStartCooldown {
            return .suppress(.autoStartCooldown)
        }
        return .start(signal.source, reason: "\(signal.activity.rawValue) detected")
    }

    private static func evaluateStop(
        settings: AutoStartSettings,
        signal: AutoStartSignal,
        state: AutoStartState
    ) -> AutoStartDecision {
        // Never stop a session the user (or a Shortcut) started.
        guard let source = state.trackingStartSource, source.isAutomatic,
              source != .shortcut, source != .carPlayShortcut, source != .workoutShortcut else {
            return .noop(reason: "already tracking")
        }
        if signal.activity == .stationary,
           let limit = settings.stationaryStopAfter,
           signal.confidence >= settings.minimumConfidence,
           signal.duration >= limit {
            return .stop(reason: "stationary for \(Int(signal.duration))s")
        }
        return .noop(reason: "already tracking")
    }
}
