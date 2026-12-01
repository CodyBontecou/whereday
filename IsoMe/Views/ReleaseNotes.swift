import SwiftUI
import AVKit

// MARK: - In-app changelog (What's new)

/// What's new, driven by the bundled CHANGELOG.md (see `Changelog`).
enum IsoMeReleaseNotes {
    /// Kept from the Notelet package this sheet replaced, so a version seen before stays seen.
    static let lastSeenVersionKey = "Notelet.LatestSeenAppVersion"
    /// The viewer's Media switch: unset follows each entry's author default; on/off overrides all.
    static let mediaPreferenceKey = "changelog.mediaPreference"

    /// The version whose notes open automatically, or nil when automatic presentation is off.
    static var presentedVersion: String? {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("--seed-screenshot-data")
            && !ProcessInfo.processInfo.arguments.contains("--show-whats-new") { return nil }
        #endif
        if RecordingHandoffStore.isReplay { return nil }

        return AppInfo.version
    }

    /// Every release up to the installed version, for Settings › What's new and Full changelog.
    static var history: [ChangelogRelease] {
        ChangelogVersion.history(Changelog.releases, current: AppInfo.version)
    }

    /// Releases to show once after an update: everything newer than the last seen version.
    static func releasesToPresent(defaults: UserDefaults = .standard) -> [ChangelogRelease] {
        guard let version = presentedVersion else { return [] }
        return ChangelogVersion.releasesToPresent(
            Changelog.releases,
            current: version,
            lastSeen: defaults.string(forKey: lastSeenVersionKey)
        )
    }
}

// MARK: - Presentation

extension View {
    /// Shows the changelog for versions newer than the last seen one, then remembers it was seen.
    func isoMeReleaseNotesSheet() -> some View {
        modifier(ReleaseNotesPresenter())
    }
}

private struct ReleaseNotesPresenter: ViewModifier {
    private struct Presentation: Identifiable {
        let releases: [ChangelogRelease]
        var id: String { releases.map(\.version).joined(separator: ",") }
    }

    @State private var presented: Presentation?

    func body(content: Content) -> some View {
        content
            .onAppear {
                guard presented == nil else { return }
                #if DEBUG
                // e2e: --show-whats-new starts from the author's media defaults (Media switch unset).
                if ProcessInfo.processInfo.arguments.contains("--show-whats-new") {
                    UserDefaults.standard.removeObject(forKey: IsoMeReleaseNotes.mediaPreferenceKey)
                }
                #endif
                let releases = IsoMeReleaseNotes.releasesToPresent()
                guard !releases.isEmpty else { return }
                presented = Presentation(releases: releases)
            }
            .sheet(item: $presented, onDismiss: {
                if let version = IsoMeReleaseNotes.presentedVersion {
                    UserDefaults.standard.set(version, forKey: IsoMeReleaseNotes.lastSeenVersionKey)
                }
            }) { presentation in
                WhatsNewSheet(releases: presentation.releases, mode: .update)
            }
    }
}

/// The plain-text changelog sheet: after an update (new versions) or from Settings (all versions).
struct WhatsNewSheet: View {
    enum Mode {
        /// Opened after an update: "Whereday updated / What's new", with Continue and Full changelog.
        case update
        /// Opened from Settings: every version.
        case history
    }

    let releases: [ChangelogRelease]
    var mode: Mode = .update
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ChangelogPage(
                releases: releases,
                caption: mode == .update
                    ? String(localized: "Whereday updated")
                    : String(localized: "Whereday \(AppInfo.version)"),
                title: mode == .update ? String(localized: "What's new") : String(localized: "Changelog"),
                showsFullChangelogLink: mode == .update && IsoMeReleaseNotes.history.count > releases.count,
                onContinue: { dismiss() }
            )
            .toolbar(.hidden, for: .navigationBar)
        }
        .presentationDragIndicator(.visible)
        .accessibilityIdentifier("whats-new-sheet")
    }
}

/// Header, versions and footer. Also the "Full changelog" destination (without a footer).
private struct ChangelogPage: View {
    let releases: [ChangelogRelease]
    let caption: String
    let title: String
    var showsFullChangelogLink = false
    var onContinue: (() -> Void)?

    @AppStorage(IsoMeReleaseNotes.mediaPreferenceKey) private var mediaPreference = ""
    @State private var collapsedVersions: Set<String> = []
    /// Per-item choices; cleared whenever the Media switch is flipped.
    @State private var mediaOverrides: [String: Bool] = [:]

    private var hasMedia: Bool { releases.contains(where: \.hasMedia) }

    /// The viewer's choice, or nil to follow each entry's `collapsed` flag.
    private var mediaChoice: Bool? {
        switch mediaPreference {
        case "on": true
        case "off": false
        default: nil
        }
    }

    private var mediaSwitch: Binding<Bool> {
        Binding(
            get: {
                mediaChoice ?? releases.contains { release in
                    release.sections.contains { $0.entries.contains { $0.media.map { !$0.collapsed } ?? false } }
                }
            },
            set: { isOn in
                mediaPreference = isOn ? "on" : "off"
                mediaOverrides = [:]
            }
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(ChangelogColors.rule)
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 4) {
                    ForEach(releases) { release in
                        versionView(release)
                    }
                }
                .padding(.horizontal, 24)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .accessibilityIdentifier("whats-new-list")
            if let onContinue {
                Divider().overlay(ChangelogColors.rule)
                footer(onContinue)
            }
        }
        .background(Color(.systemBackground).ignoresSafeArea())
    }

    // MARK: Header

    private var header: some View {
        HStack(alignment: .bottom, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(verbatim: caption)
                    .font(.system(.footnote, design: .monospaced))
                    .foregroundStyle(.secondary)
                Text(verbatim: title)
                    .font(.system(.title, design: .monospaced).bold())
                    .foregroundStyle(.primary)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("whats-new-title")
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            if hasMedia {
                Toggle(isOn: mediaSwitch) {
                    Text("Media")
                        .font(.system(.footnote, design: .monospaced))
                        .foregroundStyle(.secondary)
                }
                .fixedSize()
                .tint(ChangelogColors.accentFill)
                .frame(minHeight: 44)
                .accessibilityLabel("Show media")
                .accessibilityIdentifier("whats-new-media-switch")
            }
        }
        .padding(.horizontal, 24)
        .padding(.top, 20)
        .padding(.bottom, 16)
    }

    // MARK: Versions

    @ViewBuilder
    private func versionView(_ release: ChangelogRelease) -> some View {
        let isOpen = !collapsedVersions.contains(release.version)
        VStack(alignment: .leading, spacing: 14) {
            Button {
                if isOpen {
                    collapsedVersions.insert(release.version)
                } else {
                    collapsedVersions.remove(release.version)
                }
            } label: {
                HStack(alignment: .firstTextBaseline, spacing: 10) {
                    Text(verbatim: release.version)
                        .font(.system(.headline, design: .monospaced).bold())
                        .foregroundStyle(.primary)
                    if let date = release.date {
                        Text(verbatim: ChangelogDate.format(date))
                            .font(.system(.footnote, design: .monospaced))
                            .foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                    Text(verbatim: isOpen ? "[-]" : "[+]")
                        .font(.system(.footnote, design: .monospaced))
                        .foregroundStyle(.secondary)
                }
                .frame(minHeight: 32)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(versionAccessibilityLabel(release))
            .accessibilityValue(isOpen ? Text("Expanded") : Text("Collapsed"))
            .accessibilityHint(isOpen ? Text("Collapses this version") : Text("Expands this version"))
            .accessibilityAddTraits([.isButton, .isHeader])
            .accessibilityIdentifier("whats-new-version-\(release.version)")

            if isOpen {
                ForEach(release.sections) { section in
                    sectionView(section)
                }
            }
        }
        .padding(.top, 16)
        .padding(.bottom, 12)
    }

    private func versionAccessibilityLabel(_ release: ChangelogRelease) -> Text {
        if let date = release.date {
            return Text("Version \(release.version), \(ChangelogDate.format(date))")
        }
        return Text("Version \(release.version)")
    }

    private func sectionView(_ section: ChangelogSection) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: section.label.uppercased())
                .font(.system(.caption, design: .monospaced).bold())
                .tracking(1)
                .foregroundStyle(ChangelogColors.sectionColor(section.kind))
                .accessibilityLabel(Text(verbatim: section.label))
                .accessibilityAddTraits(.isHeader)
            VStack(alignment: .leading, spacing: 10) {
                ForEach(section.entries) { entry in
                    entryView(entry)
                }
            }
        }
    }

    private func entryView(_ entry: ChangelogEntry) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(verbatim: "-")
                .font(.system(.subheadline, design: .monospaced))
                .foregroundStyle(.secondary)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 6) {
                Text(verbatim: entry.text)
                    .font(.subheadline)
                    .foregroundStyle(.primary)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
                if let media = entry.media {
                    mediaView(media, entryID: entry.id)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    // MARK: Media

    @ViewBuilder
    private func mediaView(_ media: ChangelogMedia, entryID: String) -> some View {
        let isOpen = mediaOverrides[entryID] ?? mediaChoice ?? !media.collapsed
        let action = switch (media.kind, isOpen) {
        case (.video, true): String(localized: "Hide video")
        case (.video, false): String(localized: "Show video")
        case (.gif, true): String(localized: "Hide GIF")
        case (.gif, false): String(localized: "Show GIF")
        case (.image, true): String(localized: "Hide image")
        case (.image, false): String(localized: "Show image")
        }
        let label = isOpen ? action : action + (media.duration.map { " · \($0)" } ?? "")

        Button {
            mediaOverrides[entryID] = !isOpen
        } label: {
            HStack(spacing: 6) {
                Image(systemName: "chevron.right")
                    .font(.system(size: 10, weight: .semibold))
                    .rotationEffect(.degrees(isOpen ? 90 : 0))
                    .accessibilityHidden(true)
                Text(verbatim: label)
                    .font(.system(.footnote, design: .monospaced).weight(.medium))
            }
            .foregroundStyle(ChangelogColors.accentText)
            .frame(minHeight: 32)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: String(localized: "\(action): \(media.alt)")))
        .accessibilityValue(isOpen ? Text("Expanded") : Text("Collapsed"))
        .accessibilityIdentifier("whats-new-media-toggle-\(entryID)")

        if isOpen {
            ChangelogMediaBox(media: media)
                .padding(.top, 4)
                .padding(.bottom, 2)
                .accessibilityIdentifier("whats-new-media-\(entryID)")
        }
    }

    // MARK: Footer

    private func footer(_ onContinue: @escaping () -> Void) -> some View {
        VStack(spacing: 6) {
            Button(action: onContinue) {
                Text("Continue")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .background(RoundedRectangle(cornerRadius: 12).fill(ChangelogColors.accentFill))
                    .contentShape(RoundedRectangle(cornerRadius: 12))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("whats-new-continue")

            if showsFullChangelogLink {
                NavigationLink {
                    ChangelogPage(
                        releases: IsoMeReleaseNotes.history,
                        caption: String(localized: "Whereday \(AppInfo.version)"),
                        title: String(localized: "Changelog")
                    )
                        .navigationBarTitleDisplayMode(.inline)
                } label: {
                    Text("Full changelog")
                        .font(.subheadline)
                        .foregroundStyle(ChangelogColors.accentText)
                        .frame(minHeight: 44)
                }
                .accessibilityIdentifier("whats-new-full-changelog")
            }
        }
        .padding(.horizontal, 24)
        .padding(.top, 12)
        .padding(.bottom, 8)
    }
}

// MARK: - Media box

/// Keeps the media's aspect ratio, at most ~300 pt tall, with a type badge.
private struct ChangelogMediaBox: View {
    let media: ChangelogMedia

    private var aspect: Double { media.aspectRatio ?? 16.0 / 9.0 }

    private var badge: String {
        switch media.kind {
        case .video: media.duration.map { String(localized: "VIDEO") + " \($0)" } ?? String(localized: "VIDEO")
        case .gif: "GIF"
        case .image: String(localized: "IMAGE")
        }
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 10).fill(Color(.secondarySystemBackground))
            content
            Text(verbatim: badge)
                .font(.system(size: 11, weight: .bold, design: .monospaced))
                .tracking(0.4)
                .foregroundStyle(Color(.systemBackground))
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .background(RoundedRectangle(cornerRadius: 4).fill(Color.primary))
                .padding(8)
                .accessibilityHidden(true)
        }
        .aspectRatio(aspect, contentMode: .fit)
        .frame(maxWidth: 300 * aspect, maxHeight: 300, alignment: .leading)
        .clipShape(RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(ChangelogColors.rule, lineWidth: 1))
    }

    @ViewBuilder
    private var content: some View {
        switch media.kind {
        case .video, .gif:
            if let url = Changelog.mediaURL(media.path) {
                ChangelogVideo(url: url, alt: media.alt, loopsSilently: media.kind == .gif)
            }
        case .image:
            if let image = Changelog.mediaURL(media.path).flatMap({ UIImage(contentsOfFile: $0.path) })
                ?? UIImage(named: (media.path as NSString).lastPathComponent) {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFit()
                    .accessibilityLabel(Text(verbatim: media.alt))
            }
        }
    }
}

/// Inline player: muted autoplay loop (unless Reduce Motion is on); a tap plays or pauses,
/// and a video's first tap turns the sound on. GIF-tagged clips stay muted.
private struct ChangelogVideo: View {
    let url: URL
    let alt: String
    let loopsSilently: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var player: AVQueuePlayer?
    @State private var looper: AVPlayerLooper?
    @State private var isPlaying = false

    var body: some View {
        ZStack {
            ChangelogPlayerLayer(player: player)
            if !isPlaying {
                Circle()
                    .fill(Color.primary)
                    .frame(width: 52, height: 52)
                    .overlay(
                        Image(systemName: "play.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(Color(.systemBackground))
                            .offset(x: 2)
                    )
                    .accessibilityHidden(true)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture { togglePlayback() }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: alt))
        .accessibilityAddTraits(.isButton)
        .accessibilityHint(isPlaying ? Text("Pauses the video") : Text("Plays the video"))
        .accessibilityAction { togglePlayback() }
        .task(id: url) {
            let item = AVPlayerItem(url: url)
            let queue = AVQueuePlayer(playerItem: item)
            queue.isMuted = true
            looper = AVPlayerLooper(player: queue, templateItem: item)
            player = queue
            if !reduceMotion {
                queue.play()
                isPlaying = true
            }
        }
        .onDisappear {
            player?.pause()
            isPlaying = false
        }
    }

    private func togglePlayback() {
        guard let player else { return }
        if isPlaying {
            player.pause()
        } else {
            if !loopsSilently { player.isMuted = false }
            player.play()
        }
        isPlaying.toggle()
    }
}

private struct ChangelogPlayerLayer: UIViewRepresentable {
    final class PlayerView: UIView {
        override static var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }

    let player: AVPlayer?

    func makeUIView(context: Context) -> PlayerView {
        let view = PlayerView()
        view.playerLayer.videoGravity = .resizeAspect
        view.clipsToBounds = true
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ uiView: PlayerView, context: Context) {
        uiView.playerLayer.player = player
    }
}

// MARK: - Style

enum ChangelogColors {
    /// Whereday blue (#4170FB) darkened so white Continue text passes 4.5:1.
    static let accentFill = Color(red: 0x35 / 255, green: 0x63 / 255, blue: 0xE9 / 255)
    /// Accent text: the fill in light mode; mixed 45% toward white in dark mode to keep 4.5:1.
    static let accentText = dynamic(light: 0x3563E9, dark: 0x90A9F3)
    static let fixed = dynamic(light: 0xB4500A, dark: 0xF0A35E)
    static let rule = Color(.separator)

    static func sectionColor(_ kind: ChangelogSection.Kind) -> Color {
        switch kind {
        case .added: accentText
        case .fixed: fixed
        default: .secondary
        }
    }

    static func uiColor(_ hex: Int) -> UIColor {
        UIColor(
            red: CGFloat((hex >> 16) & 0xFF) / 255,
            green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255,
            alpha: 1
        )
    }

    private static func dynamic(light: Int, dark: Int) -> Color {
        Color(UIColor { $0.userInterfaceStyle == .dark ? uiColor(dark) : uiColor(light) })
    }
}

enum ChangelogDate {
    /// "Nov 21, 2026". Dates are calendar days in the file, so format in UTC.
    static func format(_ date: Date) -> String {
        var style = Date.FormatStyle.dateTime.month(.abbreviated).day().year()
        style.timeZone = TimeZone(identifier: "UTC")!
        return date.formatted(style)
    }
}
