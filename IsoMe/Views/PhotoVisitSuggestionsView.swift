import SwiftUI
import SwiftData
import CoreLocation

/// Visits suggested by geotagged photos. Nothing is saved until the person accepts it.
struct PhotoVisitSuggestionsView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.dismiss) private var dismiss

    @State private var suggestions: [PhotoVisitSuggestion] = []
    @State private var names: [String: String] = [:]
    @State private var extensions = 0
    @State private var isLoading = true
    @State private var accessState = PhotoLibraryManager.shared.authorizationState
    @State private var errorMessage: String?

    private let geocoder = GeocodingService()

    var body: some View {
        NavigationStack {
            Group {
                if !accessState.canRead {
                    message(String(localized: "Allow Photos access in Settings to suggest visits from geotagged photos. Your photos never leave this device."))
                } else if isLoading {
                    ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    list
                }
            }
            .background(TE.surface.ignoresSafeArea())
            .navigationTitle("Suggested from photos")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
        .task(id: extensions) { await load() }
    }

    private func message(_ text: String) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(TE.textMuted)
            .multilineTextAlignment(.center)
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityIdentifier("photo-visit-access-message")
    }

    private var list: some View {
        List {
            Section {
                ForEach(suggestions) { suggestion in
                    row(suggestion)
                }
                if suggestions.isEmpty {
                    Text("No new suggestions in this range. Places you already recorded are left alone.")
                        .font(.subheadline)
                        .foregroundStyle(TE.textMuted)
                }
            } header: {
                Text("Last \(PhotoVisitSuggestionRange.stepDays * (1 + extensions) / 7) weeks")
                    .accessibilityIdentifier("photo-visit-range")
            } footer: {
                Text("Built from the time and place of your geotagged photos, on this device. Accepted visits are marked “From photos”.")
            }
            if let errorMessage {
                Section { Text(errorMessage).font(.footnote).foregroundStyle(TE.textMuted) }
            }
            Section {
                Button("Look further back") { extensions += 1 }
                    .accessibilityIdentifier("photo-visits-further-back")
            }
        }
    }

    private func row(_ suggestion: PhotoVisitSuggestion) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(displayName(suggestion))
                .font(.body.weight(.semibold))
                .accessibilityIdentifier("photo-visit-name-\(displayName(suggestion))")
            Text("\(suggestion.arrivedAt.formatted(.dateTime.weekday(.abbreviated).month(.abbreviated).day().hour().minute())) – \(suggestion.departedAt.formatted(.dateTime.hour().minute())) · \(suggestion.photoCount) photos")
                .font(TE.mono(.caption))
                .foregroundStyle(TE.textMuted)
            HStack(spacing: 12) {
                Button("Add to Timeline") { accept(suggestion) }
                    .buttonStyle(.borderedProminent)
                    .tint(TE.inkRust)
                    .accessibilityIdentifier("photo-visit-add-\(displayName(suggestion))")
                Button("Dismiss", role: .cancel) { dismissSuggestion(suggestion) }
                    .buttonStyle(.bordered)
                    .accessibilityIdentifier("photo-visit-dismiss-\(displayName(suggestion))")
            }
        }
        .padding(.vertical, 4)
    }

    private func displayName(_ suggestion: PhotoVisitSuggestion) -> String {
        names[suggestion.id] ?? String(localized: "Photo stop")
    }

    // MARK: - Loading

    private func load() async {
        accessState = PhotoLibraryManager.shared.authorizationState
        if accessState == .notDetermined {
            accessState = await PhotoLibraryManager.shared.requestAuthorization()
        }
        guard accessState.canRead else { isLoading = false; return }

        let range = PhotoVisitSuggestionRange.range(extensions: extensions, today: Date())
        let photos = PhotoLibraryManager.shared.fetchPhotoMetadata(in: range)
        let clustered = PhotoVisitClusterer.suggestions(from: photos)

        let visits = (try? modelContext.fetch(FetchDescriptor<Visit>())) ?? []
        let recorded = visits.map { (arrivedAt: $0.arrivedAt, departedAt: $0.departedAt) }
        let dismissed = PhotoVisitDismissals.load()
        suggestions = PhotoVisitClusterer.removingOverlaps(clustered, with: recorded)
            .filter { !dismissed.contains($0.id) }
            .sorted { $0.arrivedAt > $1.arrivedAt }
        isLoading = false

        let places = (try? modelContext.fetch(FetchDescriptor<SavedPlace>())) ?? []
        for suggestion in suggestions where names[suggestion.id] == nil {
            if let place = places.first(where: { $0.contains(suggestion.coordinate) }) {
                names[suggestion.id] = place.normalizedName
            }
        }
        for suggestion in suggestions where names[suggestion.id] == nil {
            if Task.isCancelled { return }
            let location = CLLocation(latitude: suggestion.latitude, longitude: suggestion.longitude)
            if let result = try? await geocoder.reverseGeocode(location: location),
               let name = result.name ?? result.address, !name.isEmpty {
                names[suggestion.id] = name
            }
        }
    }

    // MARK: - Actions

    private func accept(_ suggestion: PhotoVisitSuggestion) {
        let store = ManualVisitStore(context: modelContext)
        let name = displayName(suggestion)
        let visit = store.createManualVisit(
            name: name,
            address: nil,
            coordinate: suggestion.coordinate,
            arrivedAt: suggestion.arrivedAt,
            departedAt: suggestion.departedAt,
            placeSource: .coreLocationGeocode,
            beforeSave: { $0.source = .photos }
        )
        if visit != nil {
            errorMessage = nil
            suggestions.removeAll { $0.id == suggestion.id }
        } else if case .overlap = store.visitMutationError {
            // A recorded visit appeared since the list loaded; it wins.
            errorMessage = String(localized: "That time already has a recorded visit, so it was left out.")
            suggestions.removeAll { $0.id == suggestion.id }
        } else {
            errorMessage = String(localized: "Couldn’t add this visit.")
        }
    }

    private func dismissSuggestion(_ suggestion: PhotoVisitSuggestion) {
        PhotoVisitDismissals.dismiss(suggestion.id)
        suggestions.removeAll { $0.id == suggestion.id }
    }
}
