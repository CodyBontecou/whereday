import Foundation
import WidgetKit

// MARK: - Recording snapshot for the Recording widget

/// Whether Whereday is recording, and since when, for the Recording Home Screen widget.
/// The app writes it into the App Group; the widget extension only reads it.
struct RecordingWidgetSnapshot: Codable, Hashable {
    var isRecording: Bool
    /// nil while not recording.
    var startedAt: Date?

    static let appGroupIdentifier = TodayWidgetSnapshot.appGroupIdentifier
    static let userDefaultsKey = "recordingWidgetSnapshot"
    static let widgetKind = "WheredayRecording"

    static let stopped = RecordingWidgetSnapshot(isRecording: false, startedAt: nil)

    func save(to defaults: UserDefaults? = UserDefaults(suiteName: RecordingWidgetSnapshot.appGroupIdentifier)) {
        guard let defaults, let encoded = try? JSONEncoder().encode(self) else { return }
        defaults.set(encoded, forKey: Self.userDefaultsKey)
    }

    static func load(from defaults: UserDefaults? = UserDefaults(suiteName: RecordingWidgetSnapshot.appGroupIdentifier)) -> RecordingWidgetSnapshot? {
        guard let defaults,
              let data = defaults.data(forKey: userDefaultsKey) else { return nil }
        return try? JSONDecoder().decode(RecordingWidgetSnapshot.self, from: data)
    }

    /// Saves the snapshot and reloads the widget when it changed.
    func publish(to defaults: UserDefaults? = UserDefaults(suiteName: RecordingWidgetSnapshot.appGroupIdentifier)) {
        guard self != Self.load(from: defaults) else { return }
        save(to: defaults)
        WidgetCenter.shared.reloadTimelines(ofKind: Self.widgetKind)
    }
}

// MARK: - Widget link

/// What the Recording widget's Start or Stop asks for. The link only opens a confirmation in the app;
/// unlike `whereday://stop`, it never changes recording by itself.
enum RecordingLinkAction: String, Hashable {
    case start, stop

    static let host = "recording"

    var url: URL? { URL(string: "whereday://\(Self.host)/\(rawValue)") }

    init?(url: URL) {
        guard url.host == Self.host, url.pathComponents.count == 2 else { return nil }
        self.init(rawValue: url.lastPathComponent)
    }
}

// MARK: - Timeline

struct RecordingEntry: TimelineEntry {
    enum State: Hashable {
        /// The elapsed time counts from `since`, when it's known.
        case recording(since: Date?)
        case stopped
        /// Whereday hasn't published anything yet.
        case unknown
    }

    let date: Date
    let state: State

    init(date: Date, snapshot: RecordingWidgetSnapshot?) {
        self.date = date
        switch snapshot {
        case nil: state = .unknown
        case let snapshot? where snapshot.isRecording:
            // A start in the future (the clock was changed) would count down.
            state = .recording(since: snapshot.startedAt.map { min($0, date) })
        default: state = .stopped
        }
    }

    /// nil opens the app without asking anything.
    var action: RecordingLinkAction? {
        switch state {
        case .recording: .stop
        case .stopped: .start
        case .unknown: nil
        }
    }

    /// One entry is enough: the timer text updates itself, and the app reloads the widget when recording changes.
    static func timeline(snapshot: RecordingWidgetSnapshot?, now: Date) -> Timeline<RecordingEntry> {
        Timeline(entries: [RecordingEntry(date: now, snapshot: snapshot)], policy: .never)
    }
}
