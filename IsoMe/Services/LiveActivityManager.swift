import ActivityKit
import Foundation
import CoreLocation
import UIKit
import SwiftData
import WidgetKit

/// Manages the Live Activity for location tracking
@MainActor
final class LiveActivityManager: ObservableObject {
    
    static let shared = LiveActivityManager()
    
    @Published private(set) var isActivityActive = false
    
    private var currentActivity: Activity<LocationActivityAttributes>?
    private var startTime: Date?
    private var locationsRecorded: Int = 0
    private var totalDistance: Double = 0
    private var lastLocation: CLLocation?
    private var currentLocationName: String?
    private var originLocationName: String?
    private var currentRemainingSeconds: Int?
    /// Fixes from the last few minutes, for the "● RECORDING · WALKING" travel-mode estimate.
    private var recentLocations: [CLLocation] = []
    private static let travelModeWindow: TimeInterval = 180
    private static let travelModeMinimumSpan: TimeInterval = 20
    /// The Live Activity now draws today's dial instead of a map thumbnail; kept at 0 for payload compatibility.
    private let mapSnapshotVersion: Int = 0

    private var usesMetricDistanceUnits: Bool {
        let key = "usesMetricDistanceUnits"
        if UserDefaults.standard.object(forKey: key) == nil {
            return true
        }
        return UserDefaults.standard.bool(forKey: key)
    }
    
    private init() {}
    
    // MARK: - Public API
    
    /// Check if Live Activities are supported and enabled
    var areActivitiesEnabled: Bool {
        ActivityAuthorizationInfo().areActivitiesEnabled
    }
    
    /// Start a new Live Activity for location tracking
    func startActivity(autoStopSeconds: Int?) {
        #if DEBUG
        print("🟡 LiveActivityManager.startActivity called")
        print("   areActivitiesEnabled: \(areActivitiesEnabled)")
        print("   Existing activities count: \(Activity<LocationActivityAttributes>.activities.count)")
        #endif

        guard areActivitiesEnabled else {
            #if DEBUG
            print("❌ Live Activities are not enabled in device Settings")
            print("   Go to Settings > Whereday > Live Activities")
            #endif
            return
        }

        // End any existing activities first
        Task {
            await endAllActivities()
            await startActivityInternal(autoStopSeconds: autoStopSeconds)
        }
    }

    private func startActivityInternal(autoStopSeconds: Int?) async {
        let startedAt = Date()
        startTime = startedAt
        locationsRecorded = 0
        totalDistance = 0
        lastLocation = nil
        currentLocationName = nil
        originLocationName = nil
        currentRemainingSeconds = autoStopSeconds
        recentLocations = []

        let attributes = LocationActivityAttributes(startTime: startedAt)
        let initialState = LocationActivityAttributes.ContentState(
            locationName: nil,
            locationsRecorded: 0,
            distanceTraveled: 0,
            remainingSeconds: autoStopSeconds,
            lastUpdate: Date(),
            usesMetricDistanceUnits: usesMetricDistanceUnits,
            mapSnapshotVersion: 0
        )

        #if DEBUG
        print("🟢 Requesting Live Activity...")
        print("   autoStopSeconds: \(String(describing: autoStopSeconds))")
        #endif

        do {
            let activity = try Activity.request(
                attributes: attributes,
                content: .init(state: initialState, staleDate: nil),
                pushType: nil
            )
            currentActivity = activity
            isActivityActive = true
            #if DEBUG
            print("✅ Started Live Activity: \(activity.id)")
            #endif
        } catch {
            #if DEBUG
            print("❌ Failed to start Live Activity: \(error)")
            #endif
        }
    }

    /// Update the Live Activity with new location data
    func updateActivity(
        location: CLLocation?,
        locationName: String? = nil,
        remainingSeconds: Int? = nil,
        storedTravelMode: TravelMode? = nil
    ) {
        guard let activity = currentActivity else { return }

        // Update distance if we have a new location
        if let newLocation = location {
            if let last = lastLocation {
                totalDistance += newLocation.distance(from: last)
            }
            lastLocation = newLocation
            locationsRecorded += 1
            recentLocations.append(newLocation)
        }
        let cutoff = Date().addingTimeInterval(-Self.travelModeWindow)
        recentLocations.removeAll { $0.timestamp < cutoff }

        if let locationName {
            currentLocationName = locationName
            if originLocationName == nil {
                originLocationName = locationName
            }
        }
        currentRemainingSeconds = remainingSeconds

        let updatedState = LocationActivityAttributes.ContentState(
            locationName: currentLocationName,
            locationsRecorded: locationsRecorded,
            distanceTraveled: totalDistance,
            remainingSeconds: currentRemainingSeconds,
            lastUpdate: Date(),
            usesMetricDistanceUnits: usesMetricDistanceUnits,
            mapSnapshotVersion: mapSnapshotVersion,
            originLocationName: originLocationName,
            latitude: lastLocation?.coordinate.latitude,
            longitude: lastLocation?.coordinate.longitude,
            travelMode: Self.liveTravelMode(for: recentLocations, stored: storedTravelMode)
        )

        Task {
            await activity.update(
                ActivityContent(state: updatedState, staleDate: nil)
            )
        }
    }

    /// End the current Live Activity
    func endActivity() async {
        guard let activity = currentActivity else { return }

        let finalState = LocationActivityAttributes.ContentState(
            locationName: String(localized: "Tracking stopped."),
            locationsRecorded: locationsRecorded,
            distanceTraveled: totalDistance,
            remainingSeconds: nil,
            lastUpdate: Date(),
            usesMetricDistanceUnits: usesMetricDistanceUnits,
            mapSnapshotVersion: mapSnapshotVersion,
            originLocationName: originLocationName
        )

        await activity.end(
            ActivityContent(state: finalState, staleDate: nil),
            dismissalPolicy: .immediate
        )

        currentActivity = nil
        isActivityActive = false
        startTime = nil
        currentLocationName = nil
        originLocationName = nil
        currentRemainingSeconds = nil
        recentLocations = []
        #if DEBUG
        print("Ended Live Activity")
        #endif
    }

    /// The mode shown while moving: the one stored on the recording (picked by hand, or the default
    /// from Settings) when there is one, otherwise the estimate. nil while standing still either way.
    static func liveTravelMode(for locations: [CLLocation], stored: TravelMode?) -> TravelMode? {
        guard let estimated = travelMode(for: locations) else { return nil }
        return stored ?? estimated
    }

    /// Estimates walk/bike/drive from the path covered by recent fixes, falling back to the
    /// latest fix's reported speed when they span too little time. nil when standing still.
    static func travelMode(for locations: [CLLocation]) -> TravelMode? {
        let ordered = locations.sorted { $0.timestamp < $1.timestamp }
        guard let first = ordered.first, let last = ordered.last else { return nil }
        let span = last.timestamp.timeIntervalSince(first.timestamp)
        if span >= travelModeMinimumSpan {
            let meters = zip(ordered, ordered.dropFirst()).reduce(0) { $0 + $1.1.distance(from: $1.0) }
            return TravelMode.infer(meters: meters, seconds: span)
        }
        guard last.speed > 0 else { return nil }
        return TravelMode.infer(averageSpeed: last.speed)
    }

    /// Forces a Live Activity redraw after the distance unit preference changes.
    func refreshDistanceUnitPreference() {
        guard currentActivity != nil else { return }
        updateActivity(
            location: nil,
            locationName: currentLocationName,
            remainingSeconds: currentRemainingSeconds
        )
    }
    
    /// End all Live Activities (useful for cleanup)
    func endAllActivities() async {
        for activity in Activity<LocationActivityAttributes>.activities {
            await activity.end(nil, dismissalPolicy: .immediate)
        }
        currentActivity = nil
        isActivityActive = false
        currentLocationName = nil
        originLocationName = nil
        currentRemainingSeconds = nil
    }
}

// MARK: - Today widget snapshot

extension LiveActivityManager {
    /// Publishes today's stays for the Home Screen widgets and the Live Activity dial.
    /// Call with visits overlapping today whenever today's visits or distance change.
    static func publishTodayWidgetSnapshot(
        visits: [Visit],
        distanceMeters: Double,
        usesMetricDistanceUnits: Bool,
        isTracking: Bool,
        recordedDayCount: Int? = nil,
        now: Date = Date()
    ) {
        let startOfDay = Calendar.current.startOfDay(for: now)
        let stays = visits
            .filter { $0.arrivedAt <= now && ($0.departedAt ?? now) >= startOfDay }
            .map {
                TodayWidgetSnapshot.Stay(
                    placeName: $0.displayName,
                    arrivedAt: $0.arrivedAt,
                    departedAt: $0.departedAt
                )
            }
        let snapshot = TodayWidgetSnapshot(
            generatedAt: now,
            stays: stays,
            distanceMeters: distanceMeters,
            usesMetricDistanceUnits: usesMetricDistanceUnits,
            isTracking: isTracking,
            recordedDayCount: recordedDayCount
        )
        // Apple Watch draws the same day dial; the receiver skips unchanged contexts.
        WatchLocationSyncReceiver.publishTodayContext(Self.watchTodayContext(from: snapshot))
        guard snapshot != TodayWidgetSnapshot.load().map({ var copy = $0; copy.generatedAt = now; return copy }) else { return }
        snapshot.save()
        for kind in TodayWidgetSnapshot.widgetKinds {
            WidgetCenter.shared.reloadTimelines(ofKind: kind)
        }
    }

    /// The watch's copy of today: stays with per-place inks (assigned in arrival order, like the
    /// widgets' `dayStays`) plus the ongoing stay for "since 13:50 · 30 min".
    static func watchTodayContext(from snapshot: TodayWidgetSnapshot) -> WatchTodayContext {
        var inkByPlace: [String: Int] = [:]
        let ordered = snapshot.stays.sorted { $0.arrivedAt < $1.arrivedAt }
        let stays = ordered.suffix(WatchTodayContext.maxStays).map { stay -> WatchTodayContext.Stay in
            let ink = inkByPlace[stay.placeName] ?? inkByPlace.count
            inkByPlace[stay.placeName] = ink
            return WatchTodayContext.Stay(
                placeName: stay.placeName,
                arrivedAt: stay.arrivedAt,
                departedAt: stay.departedAt,
                inkIndex: ink
            )
        }
        let current = ordered.last(where: { $0.departedAt == nil })
        return WatchTodayContext(
            generatedAt: snapshot.generatedAt,
            stays: Array(stays),
            currentStayName: current?.placeName,
            currentStaySince: current?.arrivedAt,
            distanceMeters: snapshot.distanceMeters,
            usesMetricDistanceUnits: snapshot.usesMetricDistanceUnits,
            recordedDayCount: snapshot.recordedDayCount
        )
    }
}

// MARK: - Atlas widget snapshot

extension LiveActivityManager {
    /// The Atlas widget's snapshot for the year of `now`. `summaries` need only cover the current
    /// year and the 30-day window (which can reach into last year), so the store is never read in
    /// full. Inks follow the order of `summaries` with Home first, like the Atlas tab's Year range.
    nonisolated static func atlasWidgetSnapshot(
        summaries: [CountryDaySummary],
        homeCountryCode: String?,
        now: Date = Date(),
        timeZone: TimeZone = .current
    ) -> AtlasWidgetSnapshot {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let year = calendar.component(.year, from: now)
        let window = CountryAtlas(summaries: summaries, homeCountryCode: homeCountryCode)
        let yearAtlas = CountryAtlas(summaries: summaries, year: year, homeCountryCode: homeCountryCode)
        var recent: [AtlasWidgetSnapshot.Day] = []
        for offset in (0..<AtlasWidgetSnapshot.squareCount).reversed() {
            guard let date = calendar.date(byAdding: .day, value: -offset, to: now) else { continue }
            let id = CountryDayCalculator.dayIdentifier(date, timeZone: timeZone)
            if let code = window.countriesByDay[id]?.first?.countryCode {
                recent.append(.init(day: id, inkIndex: window.inkIndex(for: code)))
            }
        }
        return AtlasWidgetSnapshot(
            year: year,
            days: recent,
            countryCount: yearAtlas.summaries.count,
            recordedDayCount: yearAtlas.countriesByDay.count
        )
    }

    /// Saves the Atlas snapshot and reloads the widget when it changed.
    nonisolated static func publishAtlasWidgetSnapshot(_ snapshot: AtlasWidgetSnapshot) {
        guard snapshot != AtlasWidgetSnapshot.load() else { return }
        snapshot.save()
        WidgetCenter.shared.reloadTimelines(ofKind: AtlasWidgetSnapshot.widgetKind)
    }
}

/// The one path that refreshes the Atlas widget: call `requestRefresh()` wherever country days can change.
/// It reads only this year's (and the last 30 days') visits, points and stays on a background
/// context, off the main actor, writes the snapshot to the App Group and reloads the widget when it changed.
/// Requests within a couple of seconds share one run.
actor AtlasWidgetPublisher {
    static let shared = AtlasWidgetPublisher()
    private static let coalesceDelay: Duration = .seconds(2)
    private var scheduled = false
    private var needsAnotherRun = false
    private var container: ModelContainer?

    nonisolated static func requestRefresh() {
        Task { await shared.schedule() }
    }

    /// Refreshes on launch, foreground, background and the app's visit-change notifications.
    func startObserving(container: ModelContainer) {
        guard self.container == nil else { return }
        self.container = container
        let names: [Notification.Name] = [.manualVisitsChanged, .watchLocationDataImported, .appDidBecomeActive, .appDidEnterBackground]
        for name in names {
            NotificationCenter.default.addObserver(forName: name, object: nil, queue: nil) { _ in
                AtlasWidgetPublisher.requestRefresh()
            }
        }
        schedule()
    }

    private func schedule() {
        guard container != nil else { return }
        if scheduled {
            needsAnotherRun = true
            return
        }
        scheduled = true
        Task { await run() }
    }

    private func run() async {
        repeat {
            needsAnotherRun = false
            try? await Task.sleep(for: Self.coalesceDelay)
            if let container { Self.publishNow(container: container) }
        } while needsAnotherRun
        scheduled = false
    }

    nonisolated static func publishNow(container: ModelContainer, now: Date = Date(), timeZone: TimeZone = .current) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let yearStart = calendar.date(from: DateComponents(year: calendar.component(.year, from: now), month: 1, day: 1)) ?? now
        let windowStart = calendar.date(byAdding: .day, value: -(AtlasWidgetSnapshot.squareCount + 1), to: now) ?? now
        // A day before the earliest day covers time-zone differences between a record and this device.
        let start = (calendar.date(byAdding: .day, value: -1, to: min(yearStart, windowStart)) ?? min(yearStart, windowStart))
        let firstDay = CountryDayCalculator.dayIdentifier(start, timeZone: timeZone)
        let context = ModelContext(container)
        let visits = (try? context.fetch(FetchDescriptor<Visit>(predicate: #Predicate {
            $0.countryCode != nil && ($0.departedAt == nil || $0.departedAt! >= start)
        }))) ?? []
        let points = (try? context.fetch(FetchDescriptor<LocationPoint>(predicate: #Predicate {
            $0.countryCode != nil && !$0.isOutlier && $0.timestamp >= start
        }))) ?? []
        let stays = (try? context.fetch(FetchDescriptor<CountryStay>(predicate: #Predicate { $0.lastDay >= firstDay }))) ?? []
        let homes = (try? context.fetch(FetchDescriptor<SavedPlace>(predicate: #Predicate { $0.kindRaw == "home" }))) ?? []
        let summaries = CountryDayCalculator.summaries(visits: visits, points: points, stays: stays, firstDay: firstDay, now: now)
        let home = CountryAtlas.homeCountryCode(homePlaces: homes, visits: visits, points: points)
        LiveActivityManager.publishAtlasWidgetSnapshot(
            LiveActivityManager.atlasWidgetSnapshot(summaries: summaries, homeCountryCode: home, now: now, timeZone: timeZone)
        )
    }
}
