import SwiftUI

/// What a run says on the Archive (toast now, RECENT RUNS later). Counts and dates only, never records.
enum MyselfRunText {
    static func summary(_ run: MyselfRun) -> String {
        if let failure = run.failure { return failureLine(failure) }
        if run.sentRecords == 0 {
            return run.alreadyThere > 0
                ? String(localized: "Up to date. myself.md already had these days.")
                : String(localized: "Up to date. Nothing new to send.")
        }
        return String(localized: "Sent \(run.sentRecords) new records")
    }

    static func failureLine(_ failure: MyselfRunFailure) -> String {
        switch failure {
        case .signedOut: String(localized: "Not sent: signed out of myself.md")
        case .disconnected: String(localized: "Not sent: this phone was disconnected on myself.md")
        case .wrongApp: String(localized: "Not sent: this connection belongs to another app")
        case .storageFull: String(localized: "Not sent: your myself.md storage is full")
        case .planInactive: String(localized: "Not sent: your myself.md plan has ended")
        case .appPlanInactive: String(localized: "Not sent: your Whereday plan isn't active")
        case .consentRequired: String(localized: "Not sent: a parent or guardian needs to approve myself.md")
        case .historyLimit: String(localized: "Not sent: older than the history your myself.md plan keeps")
        case .network: String(localized: "Not sent: couldn't reach myself.md. Tries again with the next export.")
        case .unreadable: String(localized: "Not sent: myself.md couldn't read a file")
        }
    }

    /// The fix button on a failed run, if there is one.
    static func fixTitle(_ failure: MyselfRunFailure) -> LocalizedStringKey? {
        switch failure {
        case .signedOut, .disconnected, .wrongApp: "SIGN IN AGAIN"
        case .storageFull: "MANAGE STORAGE"
        case .planInactive, .historyLimit: "SEE PLANS"
        case .appPlanInactive: "RESTORE PURCHASE"
        case .consentRequired: "OPEN MYSELF.MD"
        case .network, .unreadable: nil
        }
    }
}

/// MYSELF.MD RECORDS: the format is fixed, so this only explains it (canvas: Options).
struct MyselfRecordsFormatSection: View {
    var body: some View {
        VStack(spacing: 0) {
            TESectionHeader(title: "FORMAT")
            TECard(paperOpacity: 0.97) {
                TERow(showDivider: false) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("MYSELF.MD RECORDS")
                            .font(TE.mono(.caption, weight: .medium))
                            .tracking(1)
                        Text("Visits and route points, one file per day, in the format myself.md reads. Outings aren't sent yet.")
                            .font(TE.mono(.caption2))
                            .foregroundStyle(TE.textMuted)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .padding(.horizontal, 16)
            .accessibilityElement(children: .combine)
            .accessibilityIdentifier("myself-records-format")
        }
    }
}

/// MYSELF.MD ACCOUNT: who this phone sends to, with CHANGE and STOP SENDING TO MYSELF.MD.
struct MyselfAccountSection: View {
    @ObservedObject var connection: MyselfConnection
    var connect: () -> Void
    var stop: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            TESectionHeader(title: "MYSELF.MD ACCOUNT")
            TECard(paperOpacity: 0.97) {
                VStack(spacing: 0) {
                    TERow(showDivider: connection.isConnected) {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(accountTitle)
                                    .font(TE.mono(.caption, weight: .medium))
                                    .foregroundStyle(TE.textPrimary)
                                if let detail = accountDetail {
                                    Text(detail)
                                        .font(TE.mono(.caption2))
                                        .foregroundStyle(TE.textMuted)
                                }
                            }
                            Spacer(minLength: 8)
                            Button(connection.isConnected ? "CHANGE" : "CONNECT", action: connect)
                                .font(TE.mono(.caption2, weight: .bold))
                                .tracking(1)
                                .foregroundStyle(TE.accent)
                                .frame(minHeight: 44)
                                .accessibilityIdentifier("myself-account-change")
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if connection.isConnected {
                        TERow(showDivider: false) {
                            Button(role: .destructive, action: stop) {
                                Text("STOP SENDING TO MYSELF.MD")
                                    .font(TE.mono(.caption2, weight: .bold))
                                    .tracking(1)
                                    .foregroundStyle(TE.inkRust)
                                    .frame(maxWidth: .infinity, minHeight: 36, alignment: .leading)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityIdentifier("myself-stop-sending")
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
        }
        .task { if connection.isConnected { await connection.refreshStatus() } }
    }

    private var accountTitle: String {
        guard connection.isConnected else { return String(localized: "Not connected") }
        return connection.status?.account?.email
            ?? connection.status?.account?.displayName
            ?? String(localized: "Connected")
    }

    private var accountDetail: String? {
        guard connection.isConnected, let storage = connection.status?.storage, storage.quotaBytes > 0 else { return nil }
        let used = ByteCountFormatter.string(fromByteCount: storage.usedBytes, countStyle: .file)
        let quota = ByteCountFormatter.string(fromByteCount: storage.quotaBytes, countStyle: .file)
        return String(localized: "\(used) of \(quota) used")
    }
}

/// The connect sheet, the plan paywall and the stop-sending alert, attached wherever the Archive presents from.
struct MyselfPresentation: ViewModifier {
    @Binding var isConnecting: Bool
    @Binding var isStopping: Bool
    @Binding var needsPlan: Bool
    @ObservedObject var connection: MyselfConnection
    @ObservedObject var storeManager: StoreManager
    let earliestDay: Date?
    @Environment(\.openURL) private var openURL

    func body(content: Content) -> some View {
        content
            .sheet(isPresented: $isConnecting) {
                MyselfConnectView(
                    connection: connection,
                    schedule: String(localized: "With Whereday's daily export"),
                    earliestDay: earliestDay
                )
            }
            .sheet(isPresented: $needsPlan) {
                PaywallView(storeManager: storeManager, context: .export)
            }
            .alert("Stop sending to myself.md?", isPresented: $isStopping) {
                Button("Stop sending", role: .destructive) {
                    Task { await connection.stopSending() }
                }
                if let url = connection.status?.openURL {
                    Button("Open myself.md") { openURL(url) }
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("This phone stops sending. What's already on myself.md stays there; delete it in myself.md under Apps and storage.")
            }
    }
}

/// RECENT RUNS on the Archive: what each send did, newest first, with a fix on failed runs (canvas: Runs).
struct MyselfRecentRunsCard: View {
    @ObservedObject var connection: MyselfConnection
    var signIn: () -> Void
    /// Whereday's paywall, where a lapsed plan is renewed or restored.
    var showPlans: () -> Void = {}
    @Environment(\.openURL) private var openURL
    private let shown = 5

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("RECENT RUNS")
                    .font(TE.mono(.caption2))
                    .tracking(1.5)
                    .foregroundStyle(TE.textMuted)
                Spacer()
                if connection.historyPending, let from = connection.historyFrom {
                    Text("HISTORY FROM \(from) · SENDING")
                        .font(TE.mono(.caption2))
                        .foregroundStyle(TE.textMuted)
                }
            }
            .padding(.bottom, 10)

            if connection.runs.isEmpty {
                Text("Nothing sent yet. Your daily export sends what's new, or send now.")
                    .font(.footnote)
                    .foregroundStyle(TE.textMuted)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                ForEach(Array(connection.runs.prefix(shown).enumerated()), id: \.element.id) { index, run in
                    if index > 0 { Divider().overlay(TE.border).padding(.vertical, 8) }
                    row(run)
                }
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 18).fill(TE.card))
        .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(TE.border, lineWidth: 1))
        .accessibilityIdentifier("myself-recent-runs")
    }

    private func row(_ run: MyselfRun) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Image(systemName: run.succeeded ? "checkmark" : "exclamationmark.triangle")
                .font(.caption.weight(.semibold))
                .foregroundStyle(run.succeeded ? TE.accent : TE.inkRust)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(MyselfRunText.summary(run))
                    .font(.footnote)
                    .foregroundStyle(run.succeeded ? TE.textPrimary : TE.inkRust)
                    .fixedSize(horizontal: false, vertical: true)
                Text("\(run.finishedAt.formatted(date: .abbreviated, time: .shortened)) · \(kindText(run.kind))")
                    .font(TE.mono(.caption2))
                    .foregroundStyle(TE.textMuted)
            }
            Spacer(minLength: 8)
            if let failure = run.failure, let title = MyselfRunText.fixTitle(failure) {
                Button(title) { fix(run, failure) }
                    .font(TE.mono(.caption2, weight: .bold))
                    .tracking(1)
                    .foregroundStyle(TE.accent)
                    .frame(minHeight: 44)
            }
        }
        .accessibilityElement(children: .combine)
    }

    private func kindText(_ kind: MyselfRun.Kind) -> String {
        switch kind {
        case .scheduled: String(localized: "Daily export")
        case .manual: String(localized: "Sent now")
        case .backfill: String(localized: "History")
        }
    }

    private func fix(_ run: MyselfRun, _ failure: MyselfRunFailure) {
        if failure.needsSignIn { signIn(); return }
        if failure == .appPlanInactive { showPlans(); return }
        if let url = run.fixURL ?? connection.status?.openURL { openURL(url) }
    }
}
