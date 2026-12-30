import SwiftUI
import UIKit

/// Settings › Back up journal: what a complete backup holds, and the file to share or save.
/// Clear all data opens the same screen with `onDelivered`, starts the backup right away and
/// returns to its confirmation once the file has been shared or saved.
struct JournalBackupView: View {
    var onDelivered: (() -> Void)?

    @ObservedObject private var storeManager = StoreManager.shared
    @State private var model: JournalBackupModel
    @State private var showingPaywall = false
    @State private var filesToSave: SaveRequest?
    @State private var delivery: Delivery?
    @Environment(\.dismiss) private var dismiss

    private enum Delivery { case shared, saved }

    private struct SaveRequest: Identifiable {
        let id = UUID()
        let files: [URL]
    }

    init(viewModel: LocationViewModel, onDelivered: (() -> Void)? = nil) {
        self.onDelivered = onDelivered
        _model = State(initialValue: JournalBackupModel(viewModel: viewModel))
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                countsCard
                if storeManager.canExport {
                    actions
                } else {
                    locked
                }
                explanation
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        .background(TE.surface.ignoresSafeArea())
        .foregroundStyle(TE.textPrimary)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if onDelivered != nil {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
        .task {
            if onDelivered != nil, storeManager.canExport { startBackup() }
            await model.refreshCounts()
        }
        .onDisappear { model.reset() }
        .sheet(isPresented: $showingPaywall) {
            PaywallView(storeManager: storeManager, context: .export)
        }
        .sheet(item: $filesToSave) { request in
            BackupFileSaver(files: request.files) { saved in
                filesToSave = nil
                if saved { delivered(.saved) }
            }
            .ignoresSafeArea()
        }
    }

    // MARK: - Contents

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("EVERYTHING, IN ONE COPY")
                .font(TE.mono(.caption2))
                .tracking(1.5)
                .foregroundStyle(TE.textMuted)
                .fixedSize(horizontal: false, vertical: true)
            Text("Back up journal")
                .font(TE.editorial(.largeTitle))
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
        }
        .padding(.horizontal, 8)
    }

    private var countsCard: some View {
        BackPageCard {
            countRow("Visits", \.visits, id: "visits")
            BackPageDivider()
            countRow("Location points", \.points, id: "points")
            BackPageDivider()
            countRow("Outings", \.recordingSessions, id: "outings")
            BackPageDivider()
            countRow("Saved places", \.savedPlaces, id: "places")
            BackPageDivider()
            countRow("Photo matches", \.photoMoments, id: "photos")
            BackPageDivider()
            countRow("Country stays", \.countryStays, id: "stays")
        }
    }

    private func countRow(_ title: LocalizedStringKey, _ count: KeyPath<WheredayBackup.Counts, Int>, id: String) -> some View {
        BackPageRowLabel(
            title: Text(title),
            value: Text(verbatim: model.counts.map { $0[keyPath: count].formatted() } ?? "–").font(TE.mono(.footnote)),
            valueColor: TE.textPrimary,
            accessory: .none,
            minHeight: 44
        )
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("backup-count-\(id)")
    }

    private var explanation: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("A backup is one complete copy of everything Clear all data erases. Export filters and field choices never trim it.")
            Text("To restore it, choose Import a file in Settings, on this iPhone or a new one. Records that are already there are skipped.")
            Text("Large journals are split into numbered files. Keep every file together; a restore needs all of them.")
            Text("Photo matches keep references to the original photos, not the image files.")
        }
        .font(.subheadline)
        .foregroundStyle(TE.textMuted)
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 8)
    }

    private var locked: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Backups need an active Whereday plan. Restoring a backup is free.")
                .font(.subheadline)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 8)
                .accessibilityIdentifier("backup-locked")
            Button("See plans") { showingPaywall = true }
                .buttonStyle(BackPagePillButtonStyle())
                .accessibilityIdentifier("backup-plans")
        }
    }

    // MARK: - Making and delivering the file

    @ViewBuilder
    private var actions: some View {
        switch model.phase {
        case .idle:
            createButton("Create backup")
        case .working(let progress):
            workingCard(progress)
            Button("Cancel") { model.reset() }
                .buttonStyle(BackPagePillButtonStyle(kind: .outlined))
                .accessibilityIdentifier("backup-cancel")
        case .ready(let backup):
            readyCard(backup)
            Button("Share…") { share(backup) }
                .buttonStyle(BackPagePillButtonStyle())
                .accessibilityIdentifier("backup-share")
            Button("Save to Files") { filesToSave = SaveRequest(files: backup.files) }
                .buttonStyle(BackPagePillButtonStyle(kind: .outlined))
                .accessibilityIdentifier("backup-save")
        case .failed(let message, let detail):
            failedCard(message: message, detail: detail)
            createButton("Try again")
        }
    }

    private func createButton(_ title: LocalizedStringKey) -> some View {
        Button(title) { startBackup() }
            .buttonStyle(BackPagePillButtonStyle())
            .accessibilityIdentifier("backup-create")
    }

    private func workingCard(_ progress: JournalBackupProgress) -> some View {
        BackPageCard {
            VStack(alignment: .leading, spacing: 10) {
                switch progress {
                case .reading(let completed, let total):
                    Text("Reading your journal…")
                        .font(TE.editorial(.title3))
                    ProgressView(value: Double(min(completed, total)), total: Double(max(total, 1)))
                        .tint(TE.inkRust)
                case .writing:
                    Text("Writing the backup…")
                        .font(TE.editorial(.title3))
                    ProgressView()
                }
            }
            .padding(16)
        }
        .accessibilityIdentifier("backup-progress")
    }

    private func readyCard(_ backup: JournalBackup) -> some View {
        BackPageCard {
            VStack(alignment: .leading, spacing: 6) {
                Text(readyTitle)
                    .font(TE.editorial(.title3))
                    .accessibilityIdentifier("backup-ready")
                if backup.files.count == 1 {
                    Text(verbatim: backup.files[0].lastPathComponent)
                } else {
                    Text("\(backup.files.count.formatted()) files. Keep them together.")
                }
                Text(verbatim: backup.byteCount.formatted(.byteCount(style: .file)))
            }
            .font(TE.mono(.caption))
            .fixedSize(horizontal: false, vertical: true)
            .padding(16)
        }
    }

    private var readyTitle: LocalizedStringKey {
        switch delivery {
        case .shared: "Backup shared"
        case .saved: "Backup saved"
        case nil: "Backup ready"
        }
    }

    private func failedCard(message: String, detail: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("BACKUP FAILED · NO FILE WAS KEPT")
                .font(TE.mono(.caption2))
                .tracking(1.2)
                .foregroundStyle(TE.inkRust)
            Text(verbatim: message)
                .font(.subheadline)
            Text(verbatim: detail)
                .font(TE.mono(.caption2))
                .foregroundStyle(TE.textMuted)
                .textSelection(.enabled)
        }
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 18).fill(TE.card))
        .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(TE.inkRust, lineWidth: 1.5))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("backup-failed")
    }

    private func startBackup() {
        delivery = nil
        model.create()
    }

    private func share(_ backup: JournalBackup) {
        let activity = UIActivityViewController(activityItems: backup.files, applicationActivities: nil)
        activity.completionWithItemsHandler = { _, completed, _, _ in
            Task { @MainActor in
                if completed { delivered(.shared) }
            }
        }
        ExportService.presentShareSheet(activity, from: nil)
    }

    private func delivered(_ how: Delivery) {
        delivery = how
        LogManager.shared.info("Delivered journal backup", category: .export)
        onDelivered?()
    }
}

/// The system "save to a folder" picker. It copies, so the temporary files stay ours to delete.
private struct BackupFileSaver: UIViewControllerRepresentable {
    let files: [URL]
    let onFinish: (Bool) -> Void

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let picker = UIDocumentPickerViewController(forExporting: files, asCopy: true)
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ picker: UIDocumentPickerViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(onFinish: onFinish) }

    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        let onFinish: (Bool) -> Void

        init(onFinish: @escaping (Bool) -> Void) { self.onFinish = onFinish }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) { onFinish(!urls.isEmpty) }
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { onFinish(false) }
    }
}
