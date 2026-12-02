import Foundation

// MARK: - Model

/// One shipped version from CHANGELOG.md.
struct ChangelogRelease: Equatable, Identifiable {
    let version: String
    /// The `YYYY-MM-DD` date after the version, when the heading has one.
    let date: Date?
    let sections: [ChangelogSection]

    var id: String { version }

    var hasMedia: Bool {
        sections.contains { $0.entries.contains { $0.media != nil } }
    }
}

struct ChangelogSection: Equatable, Identifiable {
    enum Kind: Equatable, Hashable {
        case added, changed, fixed, removed, security
        case other(String)

        /// Display order: Added, Changed, Fixed, then Removed and Security; anything else follows.
        var rank: Int {
            switch self {
            case .added: 0
            case .changed: 1
            case .fixed: 2
            case .removed: 3
            case .security: 4
            case .other: 5
            }
        }
    }

    let kind: Kind
    let label: String
    let entries: [ChangelogEntry]

    var id: String { label }
}

struct ChangelogEntry: Equatable, Identifiable {
    /// Stable within one file: "<version>/<section>/<index>".
    let id: String
    let text: String
    let media: ChangelogMedia?
}

struct ChangelogMedia: Equatable {
    enum Kind: String, Equatable {
        case image, gif, video
    }

    let kind: Kind
    /// A bundle resource path, e.g. `ReleaseNoteVideos/route-replay.mp4`.
    let path: String
    /// Alt text, used as the accessibility label.
    let alt: String
    /// The author's default: closed until the person opens it.
    let collapsed: Bool
    /// Width / height, from `aspect=W:H`.
    let aspectRatio: Double?
    /// Display text such as `0:14`, from `duration=0:14`.
    let duration: String?
}

// MARK: - Parser

/// Parses a Keep a Changelog file into releases, newest first as written. Pure and lenient:
/// malformed input yields fewer entries, never a crash. `## [Unreleased]` is skipped defensively; the bundled
/// changelogs don't use it (the next release's notes go under its own undated version heading, which
/// `ChangelogVersion` hides until that version runs; `scripts/check_changelog.py` enforces this in CI).
enum ChangelogParser {
    static func parse(_ markdown: String) -> [ChangelogRelease] {
        var releases: [ChangelogRelease] = []

        var version: String?
        var date: Date?
        var skippingRelease = false
        var sections: [(kind: ChangelogSection.Kind, label: String, entries: [ChangelogEntry])] = []
        var currentSection: Int?
        var pendingText: String?
        var pendingMedia: ChangelogMedia?
        var pendingCanTakeMedia = false

        func flushEntry() {
            guard let text = pendingText, let version else {
                pendingText = nil
                pendingMedia = nil
                return
            }
            let cleaned = cleanText(text)
            if !cleaned.isEmpty {
                if currentSection == nil {
                    sections.append((.changed, "Changed", []))
                    currentSection = sections.count - 1
                }
                let index = currentSection!
                let id = "\(version)/\(sections[index].label)/\(sections[index].entries.count)"
                sections[index].entries.append(ChangelogEntry(id: id, text: cleaned, media: pendingMedia))
            }
            pendingText = nil
            pendingMedia = nil
        }

        func flushRelease() {
            flushEntry()
            if let version, !skippingRelease {
                // Merge repeated headings, then order the sections.
                var merged: [(kind: ChangelogSection.Kind, label: String, entries: [ChangelogEntry])] = []
                for section in sections where !section.entries.isEmpty {
                    if let existing = merged.firstIndex(where: { $0.kind == section.kind }) {
                        merged[existing].entries += section.entries
                    } else {
                        merged.append(section)
                    }
                }
                let ordered = merged.enumerated()
                    .sorted { ($0.element.kind.rank, $0.offset) < ($1.element.kind.rank, $1.offset) }
                    .map { ChangelogSection(kind: $0.element.kind, label: $0.element.label, entries: $0.element.entries) }
                releases.append(ChangelogRelease(version: version, date: date, sections: ordered))
            }
            version = nil
            date = nil
            sections = []
            currentSection = nil
        }

        let lines = markdown.replacingOccurrences(of: "\r\n", with: "\n").components(separatedBy: "\n")
        for rawLine in lines {
            let trimmed = rawLine.trimmingCharacters(in: .whitespaces)

            // Headings start at column 0; an indented one is an example in a code block.
            if rawLine.hasPrefix("## ") {
                flushRelease()
                guard let heading = parseVersionHeading(String(trimmed.dropFirst(3))) else {
                    skippingRelease = true
                    version = nil
                    continue
                }
                skippingRelease = heading.version.lowercased() == "unreleased"
                version = heading.version
                date = heading.date
                continue
            }

            if rawLine.hasPrefix("# ") { // a new top-level title ends the current release
                flushRelease()
                skippingRelease = true
                continue
            }

            guard version != nil, !skippingRelease else { continue }

            if rawLine.hasPrefix("### ") {
                flushEntry()
                let label = String(trimmed.dropFirst(4)).trimmingCharacters(in: .whitespaces)
                let kind = sectionKind(label)
                let display = displayLabel(kind: kind, heading: label)
                sections.append((kind, display, []))
                currentSection = sections.count - 1
                continue
            }

            let isIndented = rawLine.hasPrefix(" ") || rawLine.hasPrefix("\t")

            if !isIndented, trimmed.hasPrefix("- ") || trimmed.hasPrefix("* ") {
                flushEntry()
                pendingText = String(trimmed.dropFirst(2))
                pendingCanTakeMedia = true
                continue
            }

            if trimmed.isEmpty {
                // A blank line ends the bullet; the media line must sit directly under it.
                pendingCanTakeMedia = false
                if pendingText != nil { flushEntry() }
                continue
            }

            guard pendingText != nil else { continue }

            if isIndented, trimmed.hasPrefix("![") {
                if pendingCanTakeMedia, pendingMedia == nil, let media = parseMedia(trimmed) {
                    pendingMedia = media
                }
                pendingCanTakeMedia = false
                continue
            }

            if isIndented {
                // A wrapped bullet: continue the same entry.
                pendingText! += " " + trimmed
            }
        }
        flushRelease()
        return releases
    }

    // MARK: Headings

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "UTC")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    /// `[1.2.3] - 2026-11-30`, `1.2.3 - 2026-11-30`, `[1.2.3]` or `[Unreleased]`.
    static func parseVersionHeading(_ heading: String) -> (version: String, date: Date?)? {
        var rest = heading.trimmingCharacters(in: .whitespaces)
        let version: String
        if rest.hasPrefix("[") {
            guard let close = rest.firstIndex(of: "]") else { return nil }
            version = String(rest[rest.index(after: rest.startIndex)..<close]).trimmingCharacters(in: .whitespaces)
            rest = String(rest[rest.index(after: close)...])
            // `[1.2.3](compare-url)`
            if rest.hasPrefix("("), let end = rest.firstIndex(of: ")") {
                rest = String(rest[rest.index(after: end)...])
            }
        } else {
            let parts = rest.split(separator: " ", maxSplits: 1)
            guard let first = parts.first else { return nil }
            version = String(first)
            rest = parts.count > 1 ? String(parts[1]) : ""
        }
        guard !version.isEmpty else { return nil }
        let dateText = rest
            .trimmingCharacters(in: .whitespaces)
            .trimmingCharacters(in: CharacterSet(charactersIn: "-–— "))
        let date = dateText.count >= 10 ? dateFormatter.date(from: String(dateText.prefix(10))) : nil
        return (version, date)
    }

    static func sectionKind(_ heading: String) -> ChangelogSection.Kind {
        switch heading.lowercased() {
        case "added", "new", "new features", "features": .added
        case "changed", "improved", "improvements": .changed
        case "fixed", "fixes", "bug fixes": .fixed
        case "removed": .removed
        case "security": .security
        default: .other(heading)
        }
    }

    private static func displayLabel(kind: ChangelogSection.Kind, heading: String) -> String {
        switch kind {
        case .added: "Added"
        case .changed: "Changed"
        case .fixed: "Fixed"
        case .removed: "Removed"
        case .security: "Security"
        case .other(let label): label
        }
    }

    // MARK: Media

    /// `![alt](path "flags")`, flags space separated: `image|gif|video`, `collapsed`,
    /// `aspect=W:H`, `duration=M:SS`.
    static func parseMedia(_ line: String) -> ChangelogMedia? {
        guard line.hasPrefix("!["),
              let altEnd = line.range(of: "]("),
              let close = line.lastIndex(of: ")"),
              altEnd.upperBound <= close else { return nil }
        let alt = String(line[line.index(line.startIndex, offsetBy: 2)..<altEnd.lowerBound])
        let inside = String(line[altEnd.upperBound..<close]).trimmingCharacters(in: .whitespaces)

        var path = inside
        var flags: [String] = []
        if let quote = inside.firstIndex(of: "\"") {
            path = String(inside[..<quote]).trimmingCharacters(in: .whitespaces)
            let title = inside[inside.index(after: quote)...].replacingOccurrences(of: "\"", with: "")
            flags = title.split(separator: " ").map { String($0).lowercased() }
        }
        guard !path.isEmpty else { return nil }

        var kind: ChangelogMedia.Kind?
        var collapsed = false
        var aspect: Double?
        var duration: String?
        for flag in flags {
            if let explicit = ChangelogMedia.Kind(rawValue: flag) {
                kind = explicit
            } else if flag == "collapsed" {
                collapsed = true
            } else if flag.hasPrefix("aspect=") {
                aspect = parseAspect(String(flag.dropFirst("aspect=".count)))
            } else if flag.hasPrefix("duration=") {
                let value = String(flag.dropFirst("duration=".count))
                duration = value.isEmpty ? nil : value
            }
        }

        return ChangelogMedia(
            kind: kind ?? inferKind(path),
            path: path,
            alt: alt.trimmingCharacters(in: .whitespaces),
            collapsed: collapsed,
            aspectRatio: aspect,
            duration: duration
        )
    }

    private static func parseAspect(_ text: String) -> Double? {
        let parts = text.split(whereSeparator: { $0 == ":" || $0 == "/" })
        if parts.count == 2, let w = Double(parts[0]), let h = Double(parts[1]), w > 0, h > 0 {
            return w / h
        }
        if parts.count == 1, let ratio = Double(parts[0]), ratio > 0 { return ratio }
        return nil
    }

    static func inferKind(_ path: String) -> ChangelogMedia.Kind {
        switch (path as NSString).pathExtension.lowercased() {
        case "mp4", "mov", "m4v": .video
        case "gif": .gif
        default: .image
        }
    }

    // MARK: Text

    private static let prReference = try! NSRegularExpression(
        pattern: #"\s*\((?:\[?#\d+\]?(?:\([^)]*\))?(?:,\s*)?)+\)"#
    )
    private static let markdownLink = try! NSRegularExpression(pattern: #"\[([^\]]*)\]\([^)]*\)"#)
    private static let emphasis = try! NSRegularExpression(pattern: #"(\*\*|__)(.+?)\1"#)

    /// Plain display text: PR/issue refs like ` (#452)` removed, links reduced to their text,
    /// inline code and bold markers dropped, whitespace collapsed.
    static func cleanText(_ text: String) -> String {
        var result = text
        result = replace(prReference, in: result, with: "")
        result = replace(markdownLink, in: result, with: "$1")
        result = replace(emphasis, in: result, with: "$2")
        result = result.replacingOccurrences(of: "`", with: "")
        result = result.split(whereSeparator: \.isWhitespace).joined(separator: " ")
        return result
    }

    private static func replace(_ regex: NSRegularExpression, in text: String, with template: String) -> String {
        regex.stringByReplacingMatches(
            in: text,
            range: NSRange(text.startIndex..., in: text),
            withTemplate: template
        )
    }
}

// MARK: - Versions

enum ChangelogVersion {
    /// Numeric, component-wise: 2.0 == 2.0.0 < 2.0.1 < 2.0.10. Non-numeric suffixes are ignored.
    static func compare(_ lhs: String, _ rhs: String) -> ComparisonResult {
        let a = components(lhs), b = components(rhs)
        for i in 0..<max(a.count, b.count) {
            let x = i < a.count ? a[i] : 0
            let y = i < b.count ? b[i] : 0
            if x != y { return x < y ? .orderedAscending : .orderedDescending }
        }
        return .orderedSame
    }

    private static func components(_ version: String) -> [Int] {
        version.split(separator: ".").map { part in
            Int(part.prefix(while: \.isNumber)) ?? 0
        }
    }

    /// What to show after launch: every release newer than `lastSeen` up to `current`. With no
    /// recorded version (a fresh install, or one that never saw a sheet) only the current
    /// version's notes, as before.
    static func releasesToPresent(
        _ releases: [ChangelogRelease],
        current: String,
        lastSeen: String?
    ) -> [ChangelogRelease] {
        guard let lastSeen else {
            return releases.filter { compare($0.version, current) == .orderedSame }
        }
        guard compare(lastSeen, current) == .orderedAscending else { return [] }
        return releases.filter {
            compare($0.version, lastSeen) == .orderedDescending
                && compare($0.version, current) != .orderedDescending
        }
    }

    /// The full history (Settings › What's new, Full changelog): every release up to `current`,
    /// never one newer than the installed version.
    static func history(_ releases: [ChangelogRelease], current: String) -> [ChangelogRelease] {
        releases.filter { compare($0.version, current) != .orderedDescending }
    }
}

// MARK: - Loading

enum Changelog {
    /// The English file, plus optional `CHANGELOG.<lang>.md` translations in the bundle.
    static let resourceName = "CHANGELOG"

    /// Bundled releases, newest first, in the person's preferred language when a translation
    /// ships, otherwise English.
    static let releases: [ChangelogRelease] = load()

    static func load(
        bundle: Bundle = .main,
        preferredLanguages: [String] = Locale.preferredLanguages
    ) -> [ChangelogRelease] {
        guard let url = resourceURL(bundle: bundle, preferredLanguages: preferredLanguages),
              let text = try? String(contentsOf: url, encoding: .utf8) else { return [] }
        return ChangelogParser.parse(text)
    }

    static func resourceURL(bundle: Bundle, preferredLanguages: [String]) -> URL? {
        for language in preferredLanguages {
            // English is the base file; a later language must not win over it.
            if language.lowercased().hasPrefix("en") { break }
            for candidate in languageCandidates(language) {
                if let url = bundle.url(forResource: "\(resourceName).\(candidate)", withExtension: "md") {
                    return url
                }
            }
        }
        return bundle.url(forResource: resourceName, withExtension: "md")
    }

    /// "pt-BR" → ["pt-BR", "pt"]; "zh-Hans-CN" → ["zh-Hans-CN", "zh-Hans", "zh"]. English uses the base file.
    static func languageCandidates(_ identifier: String) -> [String] {
        let parts = identifier.replacingOccurrences(of: "_", with: "-").split(separator: "-").map(String.init)
        guard let language = parts.first, language.lowercased() != "en" else { return [] }
        return (1...parts.count).reversed().map { parts.prefix($0).joined(separator: "-") }
    }

    /// Resolves a media path. Xcode groups copy resources flat into the bundle, so a
    /// `Folder/name.ext` path falls back to `name.ext` at the bundle root.
    static func mediaURL(_ path: String, bundle: Bundle = .main) -> URL? {
        let ns = path as NSString
        let name = (ns.lastPathComponent as NSString).deletingPathExtension
        let ext = ns.pathExtension
        let directory = ns.deletingLastPathComponent
        if !directory.isEmpty,
           let url = bundle.url(forResource: name, withExtension: ext, subdirectory: directory) {
            return url
        }
        return bundle.url(forResource: name, withExtension: ext)
    }
}
