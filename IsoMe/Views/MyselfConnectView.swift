import SwiftUI

/// "Connect to myself.md": what leaves the device, then sign-in. Shown before the first connection (canvas: Connect).
struct MyselfConnectView: View {
    @ObservedObject var connection: MyselfConnection
    /// The schedule in words for myself.md's Apps and storage page.
    let schedule: String
    /// Oldest recorded day, offered as "Also send history from".
    let earliestDay: Date?
    var onConnected: () -> Void = {}

    @Environment(\.dismiss) private var dismiss
    @State private var sendHistory = true

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .top) {
                    BackPageHeader(caption: "DATA LEAVES YOUR DEVICE", title: "Connect to myself.md")
                    BackPageCircleButton(systemImage: "xmark", label: "Close") { dismiss() }
                }
                .padding(.leading, 24)
                .padding(.trailing, 20)
                .padding(.top, 20)

                Text("Your places and visits go to your own myself.md account, where you can explore them on the web next to your health and screen time.")
                    .font(.subheadline)
                    .foregroundStyle(TE.textMuted)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 24)
                    .padding(.top, 14)

                BackPageCard {
                    bullet("lock", "Encrypted at rest. Only you can see it until you share.")
                    BackPageDivider()
                    bullet("sparkles", "myself.md reads it to run your agents and insights across apps, like time away from home next to your sleep.")
                    BackPageDivider()
                    bullet("person.2", "Nothing is shared with anyone until you choose, person by person, on myself.md.")
                }
                .padding(.horizontal, 16)
                .padding(.top, 20)

                VStack(alignment: .leading, spacing: 4) {
                    Text("PLACES ARE SENSITIVE")
                        .font(TE.mono(.caption2))
                        .tracking(1.2)
                        .foregroundStyle(TE.inkRust)
                    Text("They're never shared, even under \u{201C}Share all\u{201D}, unless you turn places on for that person.")
                        .font(.footnote)
                        .foregroundStyle(TE.textMuted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(16)
                .background(RoundedRectangle(cornerRadius: 18).fill(TE.card))
                .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(TE.inkRust, lineWidth: 1.5))
                .padding(.horizontal, 16)
                .padding(.top, 14)
                .accessibilityElement(children: .combine)

                if let earliestDay {
                    BackPageCard {
                        Toggle(isOn: $sendHistory) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Also send history")
                                    .font(.subheadline.weight(.medium))
                                Text("From \(earliestDay.formatted(date: .abbreviated, time: .omitted)). Newest days go first.")
                                    .font(TE.mono(.caption2))
                                    .foregroundStyle(TE.textMuted)
                            }
                        }
                        .toggleStyle(TEToggleStyle())
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .accessibilityIdentifier("myself-send-history")
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 14)
                }

                if let failure = connection.connectFailure {
                    Text(failureText(failure))
                        .font(.footnote)
                        .foregroundStyle(TE.inkRust)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.horizontal, 24)
                        .padding(.top, 14)
                        .accessibilityIdentifier("myself-connect-error")
                }
            }
            .padding(.bottom, 24)
        }
        .scrollIndicators(.hidden)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            VStack(spacing: 8) {
                connectButton(.apple, title: "Continue with Apple", image: "apple.logo", kind: .filled)
                connectButton(.google, title: "Continue with Google", image: "globe", kind: .outlined)
                Text("Included with your Whereday plan. Already claimed myself.md access? Use the same account. Stop sending any time in Archive.")
                    .font(.caption)
                    .foregroundStyle(TE.textMuted)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 4)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
            .background(TE.surface.ignoresSafeArea(edges: .bottom))
        }
        .background(TE.surface.ignoresSafeArea())
        .foregroundStyle(TE.textPrimary)
        .onChange(of: connection.phase) { _, phase in
            if phase == .connected {
                onConnected()
                dismiss()
            }
        }
    }

    private func connectButton(_ provider: MyselfOAuth.Provider, title: LocalizedStringKey, image: String, kind: BackPagePillButtonStyle.Kind) -> some View {
        Button {
            let from = sendHistory ? earliestDay.map { MyselfArtifactBuilder.dayString($0, calendar: MyselfArtifactBuilder.gregorian(.current)) } : nil
            Task { await connection.connect(provider: provider, schedule: schedule, historyFrom: from) }
        } label: {
            HStack(spacing: 10) {
                if connection.phase == .connecting {
                    ProgressView()
                } else {
                    Image(systemName: image).accessibilityHidden(true)
                }
                Text(title)
            }
        }
        .buttonStyle(BackPagePillButtonStyle(kind: kind, font: .body.weight(.semibold), minHeight: 52))
        .disabled(connection.phase == .connecting)
        .accessibilityIdentifier("myself-connect-\(provider.rawValue)")
    }

    private func bullet(_ image: String, _ text: LocalizedStringKey) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: image)
                .font(.footnote.weight(.medium))
                .foregroundStyle(TE.accent)
                .frame(width: 22)
                .accessibilityHidden(true)
            Text(text)
                .font(.footnote)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
    }

    private func failureText(_ failure: MyselfConnection.ConnectFailure) -> String {
        switch failure {
        case .purchaseRequired:
            String(localized: "myself.md comes with a Whereday plan. Use the Apple Account that has your plan, or restore purchases, then try again. If this plan is already connected to another myself.md account, sign in with that one.")
        case .consentRequired:
            String(localized: "A parent or guardian needs to approve myself.md first. They can do it on myself.md, then try again.")
        case .signInFailed:
            String(localized: "Signing in to myself.md didn't finish. Try again.")
        case .network:
            String(localized: "Couldn't reach myself.md. Check your connection and try again.")
        }
    }
}
