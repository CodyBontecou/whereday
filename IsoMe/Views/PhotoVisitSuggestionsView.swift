import SwiftUI
import SwiftData
import CoreLocation

/// Suggested visits built from geotagged photos. Nothing is saved until the user accepts it.
struct PhotoVisitSuggestionsView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.dismiss) private var dismiss

    /// Weeks of history searched; starts at the onboarding heatmap window.
    @State private var weeks = PhotoVisitSuggestionRange.defaultWeeks
    @State private var suggestions: [SuggestedPhotoVisit] = []
    @State private var names: [String: (name: String, address: String?, isSaved: Bool)] = [:]
    @State private var accessState = PhotoLibraryManager.shared.authorizationState
    @State private var message: String?
    @State private var isLoading = false

    var body: some View {
        NavigationStack {
            List {
                if !accessState.canRead {
                    Text("Allow Photos access in Settings to suggest visits from your geotagged photos.")
                        .accessibilityIdentifier("photo-visit-access-message")
                } else if suggestions.isEmpty && !isLoading {
                    Text("No suggestions in the last \(weeks) weeks.")
                        .accessibilityIdentifier("photo-visit-empty")
                }
                if accessState.canRead {
                    Text("Showing the last \(weeks) weeks")
                        .font(.footnote)
                        .accessibilityIdentifier("photo-visit-range")
                }
                ForEach(Array(suggestions.enumerated()), id: \.element.id) { index, suggestion in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(names[suggestion.id]?.name ?? String(localized: "Photo stop"))
                            .font(.headline)
                            .accessibilityIdentifier("photo-visit-suggestion-\(index)")
                        Text("\(suggestion.arrivedAt.formatted(date: .abbreviated, time: .shortened)) – \(suggestion.departedAt.formatted(date: .omitted, time: .shortened)) · \(suggestion.photoCount) photos")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                        HStack {
                            Button("Add to Timeline") { accept(suggestion) }
                                .buttonStyle(.borderedProminent)
                            Button("Dismiss") { dismissSuggestion(suggestion) }
                                .buttonStyle(.bordered)
                        }
                    }
                    .padding(.vertical, 4)
                }
                if let message {
                    Text(message).font(.footnote).foregroundStyle(.red)
                }
                if accessState.canRead {
                    Button("Look further back") {
                        weeks += PhotoVisitSuggestionRange.defaultWeeks
                        load()
                    }
                    .accessibilityIdentifier("photo-visit-further-back")
                }
            }
            .navigationTitle("Suggested from photos")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
            .task {
                accessState = await PhotoLibraryManager.shared.requestAuthorization()
                load()
            }
        }
    }

    private func load() {
        guard accessState.canRead else { return }
        isLoading = true
        let range = PhotoVisitSuggestionRange.dates(weeks: weeks)
        let photos = PhotoLibraryManager.shared.fetchPhotoMetadata(in: range).compactMap { item -> PhotoAssetMetadata? in
            guard let coordinate = item.photoGPSCoordinate else { return nil }
            return PhotoAssetMetadata(
                assetLocalIdentifier: item.assetLocalIdentifier, takenAt: item.takenAt,
                latitude: coordinate.latitude, longitude: coordinate.longitude, coordinateSource: .photoGPS
            )
        }
        let visits = (try? modelContext.fetch(FetchDescriptor<Visit>(
            predicate: #Predicate { $0.arrivedAt <= range.upperBound }
        ))) ?? []
        suggestions = PhotoVisitClusterer.removingOverlaps(
            PhotoVisitClusterer.cluster(photos).filter { $0.departedAt >= range.lowerBound },
            existing: visits.map { ($0.arrivedAt, $0.departedAt) },
            dismissed: PhotoVisitSuggestionRange.dismissedIDs()
        ).sorted { $0.arrivedAt > $1.arrivedAt }
        isLoading = false

        // Saved places name a stop first; reverse geocoding covers the rest.
        let savedPlaces = (try? modelContext.fetch(FetchDescriptor<SavedPlace>())) ?? []
        for suggestion in suggestions where names[suggestion.id] == nil {
            if let place = savedPlaces
                .filter({ $0.contains(suggestion.coordinate) })
                .min(by: { $0.distanceMeters(to: suggestion.coordinate) < $1.distanceMeters(to: suggestion.coordinate) }) {
                names[suggestion.id] = (place.name, place.address, true)
            }
        }
        let pending = suggestions.filter { names[$0.id] == nil }
        Task {
            for suggestion in pending {
                guard let result = try? await GeocodingService().reverseGeocode(
                    location: CLLocation(latitude: suggestion.latitude, longitude: suggestion.longitude)
                ), let name = result.name else { continue }
                names[suggestion.id] = (name, result.address, false)
            }
        }
    }

    private func accept(_ suggestion: SuggestedPhotoVisit) {
        let store = ManualVisitStore(context: modelContext)
        let resolved = names[suggestion.id]
        let saved = store.createManualVisit(
            name: resolved?.name ?? String(localized: "Photo stop"),
            address: resolved?.address,
            coordinate: suggestion.coordinate,
            arrivedAt: suggestion.arrivedAt,
            departedAt: suggestion.departedAt,
            placeSource: resolved?.isSaved == false ? .coreLocationGeocode : .userEntered,
            source: .photos
        )
        if saved != nil {
            message = nil
            suggestions.removeAll { $0.id == suggestion.id }
        } else {
            message = store.visitMutationError?.errorDescription
        }
    }

    private func dismissSuggestion(_ suggestion: SuggestedPhotoVisit) {
        PhotoVisitSuggestionRange.dismiss(suggestion.id)
        suggestions.removeAll { $0.id == suggestion.id }
    }
}

enum PhotoVisitSuggestionRange {
    static let defaultWeeks = 12
    private static let dismissedKey = "dismissedPhotoVisitSuggestions"

    static func dates(weeks: Int, now: Date = Date(), calendar: Calendar = .current) -> ClosedRange<Date> {
        let start = calendar.date(byAdding: .day, value: -weeks * 7, to: calendar.startOfDay(for: now)) ?? now
        return start...now
    }

    static func dismissedIDs(_ defaults: UserDefaults = .standard) -> Set<String> {
        Set(defaults.stringArray(forKey: dismissedKey) ?? [])
    }

    static func dismiss(_ id: String, defaults: UserDefaults = .standard) {
        defaults.set(Array(dismissedIDs(defaults).union([id])), forKey: dismissedKey)
    }
}
