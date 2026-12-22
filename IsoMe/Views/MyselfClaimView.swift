import SwiftUI

/// Build-time rollout switch for the Settings row and the `whereday://myself/claim` link.
enum MyselfClaimFeature {
    static let isEnabled = false
}

/// "myself.md included": a paid Whereday plan includes myself.md. There's no separate claim any more: connecting from
/// the Archive proves the purchase and signs in at once (docs/cloud/myself-destination.md).
struct MyselfClaimView: View {
    let app: String
    @ObservedObject private var connection = MyselfConnection.shared
    @Environment(\.dismiss) private var dismiss
    @State private var showingConnect = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .top) {
                    BackPageHeader(caption: "INCLUDED WITH YOUR PLAN", title: "myself.md included")
                    BackPageCircleButton(systemImage: "xmark", label: "Close") { dismiss() }
                }
                .padding(.leading, 24)
                .padding(.trailing, 20)
                .padding(.top, 20)

                Text("Your Whereday plan includes myself.md: your own cloud, where you explore your places on the web next to your health and screen time.")
                    .font(.subheadline)
                    .foregroundStyle(TE.textMuted)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 24)
                    .padding(.top, 14)

                BackPageCard {
                    step(1, title: "Connect to myself.md",
                         detail: "Whereday checks your plan with the App Store and signs you in. Already have myself.md? Use the same account.",
                         done: connection.isConnected)
                    BackPageDivider()
                    step(2, title: "Your places go to your account",
                         detail: "Visits and routes are sent with your daily export. Nothing is shared until you choose, person by person.",
                         done: connection.isConnected)
                }
                .padding(.horizontal, 16)
                .padding(.top, 20)

                if connection.isConnected {
                    Text("Connected. Change it or stop sending in Archive › All options.")
                        .font(.footnote)
                        .foregroundStyle(TE.textMuted)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.horizontal, 24)
                        .padding(.top, 14)
                }
            }
            .padding(.bottom, 24)
        }
        .scrollIndicators(.hidden)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            VStack(spacing: 6) {
                if !connection.isConnected {
                    Button("Connect to myself.md") { showingConnect = true }
                        .buttonStyle(BackPagePillButtonStyle(kind: .filled, font: .body.weight(.semibold), minHeight: 56))
                }
                Button(connection.isConnected ? "Done" : "Not now") { dismiss() }
                    .font(.subheadline)
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .buttonStyle(.plain)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
            .background(TE.surface.ignoresSafeArea(edges: .bottom))
        }
        .background(TE.surface.ignoresSafeArea())
        .foregroundStyle(TE.textPrimary)
        .sheet(isPresented: $showingConnect) {
            MyselfConnectView(connection: connection, schedule: String(localized: "With Whereday's daily export"), earliestDay: nil)
        }
    }

    private func step(_ number: Int, title: LocalizedStringKey, detail: LocalizedStringKey, done: Bool) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text(verbatim: "\(number)")
                .font(TE.editorial(.subheadline))
                .foregroundStyle(done ? TE.surface : TE.textPrimary)
                .frame(width: 28, height: 28)
                .background(Circle().fill(done ? TE.placeInks[1] : TE.dialTrack))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.footnote.weight(.semibold))
                Text(detail)
                    .font(.footnote)
                    .foregroundStyle(TE.textMuted)
            }
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .accessibilityElement(children: .combine)
    }
}
