import XCTest
@testable import IsoMe

final class ChangelogParserTests: XCTestCase {
    private let sample = """
    # Changelog

    Intro text, with an example that must not parse:

        ## [9.9.9] - 2030-01-01
        - Not a real entry.

    ## [Unreleased]

    ### Added
    - Work in progress that must stay hidden.

    ## [4.1.0] - 2026-11-30

    ### Fixed
    - A fix (#452).

    ### Added
    - Clinical records are back. See [the guide](https://example.com/guide) and `Settings`.
      ![Turning on Clinical Records](changelog-media/4.1.0-clinical.mp4 "video collapsed aspect=9:16 duration=0:14")
    - A long entry that wraps
      onto a second line.

    ### Changed
    - **Faster** exports (#12, #13).

    ## [4.0.2] - 2026-11-22

    ### New Features
    - Date presets.
      ![Typing a pattern](media/pattern.gif)
    - Second entry.
      ![First](a.png "image")
      ![Second is ignored](b.png "image")

    ### Security
    - Hardened something.

    ### Removed
    - Dropped an old option.

    ### Fixed
    - Another fix.

    ## [4.0.0]

    ### Added
    - Undated release.
    """

    func testParsesVersionsDatesAndSkipsUnreleased() throws {
        let releases = ChangelogParser.parse(sample)
        XCTAssertEqual(releases.map(\.version), ["4.1.0", "4.0.2", "4.0.0"])

        let calendar = Calendar(identifier: .gregorian)
        var utc = calendar
        utc.timeZone = TimeZone(identifier: "UTC")!
        let date = try XCTUnwrap(releases[0].date)
        XCTAssertEqual(utc.dateComponents([.year, .month, .day], from: date), DateComponents(year: 2026, month: 11, day: 30))
        XCTAssertNil(releases[2].date)
        XCTAssertFalse(releases.flatMap(\.sections).flatMap(\.entries).contains { $0.text.contains("Work in progress") })
        XCTAssertFalse(releases.flatMap(\.sections).flatMap(\.entries).contains { $0.text.contains("Not a real entry") })
    }

    func testSectionsAreOrderedAddedChangedFixedThenOthers() {
        let releases = ChangelogParser.parse(sample)
        XCTAssertEqual(releases[0].sections.map(\.label), ["Added", "Changed", "Fixed"])
        XCTAssertEqual(releases[1].sections.map(\.kind), [.added, .fixed, .removed, .security])
        XCTAssertEqual(releases[1].sections.first?.label, "Added", "New Features is shown as Added")
    }

    func testCleansTextAndJoinsWrappedLines() {
        let releases = ChangelogParser.parse(sample)
        let added = releases[0].sections[0].entries
        XCTAssertEqual(added[0].text, "Clinical records are back. See the guide and Settings.")
        XCTAssertEqual(added[1].text, "A long entry that wraps onto a second line.")
        XCTAssertEqual(releases[0].sections[1].entries[0].text, "Faster exports.")
        XCTAssertEqual(releases[0].sections[2].entries[0].text, "A fix.")
    }

    func testParsesMediaFlagsAndInfersKind() throws {
        let releases = ChangelogParser.parse(sample)
        let video = try XCTUnwrap(releases[0].sections[0].entries[0].media)
        XCTAssertEqual(video.kind, .video)
        XCTAssertEqual(video.path, "changelog-media/4.1.0-clinical.mp4")
        XCTAssertEqual(video.alt, "Turning on Clinical Records")
        XCTAssertTrue(video.collapsed)
        XCTAssertEqual(try XCTUnwrap(video.aspectRatio), 9.0 / 16.0, accuracy: 0.0001)
        XCTAssertEqual(video.duration, "0:14")
        XCTAssertNil(releases[0].sections[0].entries[1].media)

        let gif = try XCTUnwrap(releases[1].sections[0].entries[0].media)
        XCTAssertEqual(gif.kind, .gif)
        XCTAssertFalse(gif.collapsed)
        XCTAssertNil(gif.aspectRatio)

        let image = try XCTUnwrap(releases[1].sections[0].entries[1].media)
        XCTAssertEqual(image.alt, "First", "only one media item per entry")
        XCTAssertEqual(image.kind, .image)
        XCTAssertTrue(releases.contains(where: \.hasMedia))
    }

    func testMalformedInputDoesNotCrash() {
        let inputs = [
            "",
            "## ",
            "## [",
            "## []",
            "### Added\n- orphan",
            "## [1.0] - not-a-date\n- no section\n  ![](\n  ![x](",
            "## [1.0]\n### Fixed\n-\n- \n  ![alt](path \"video aspect=0:0 duration=\")",
            String(repeating: "## [1.0]\n### Added\n- x\n", count: 200),
            "## [2.0]\r\n### Added\r\n- Windows line endings\r\n",
        ]
        for input in inputs {
            _ = ChangelogParser.parse(input)
        }
        let orphan = ChangelogParser.parse("## [1.0] - not-a-date\n- no section")
        XCTAssertEqual(orphan.first?.sections.first?.entries.first?.text, "no section")
        XCTAssertNil(orphan.first?.date)
        let broken = ChangelogParser.parse("## [1.0]\n### Fixed\n- x\n  ![alt](path \"video aspect=0:0\")")
        XCTAssertNil(broken.first?.sections.first?.entries.first?.media?.aspectRatio)
        XCTAssertEqual(ChangelogParser.parse("## [2.0]\r\n### Added\r\n- Windows line endings\r\n").first?.sections.first?.entries.first?.text, "Windows line endings")
    }

    func testMediaMustSitDirectlyUnderItsBullet() {
        let releases = ChangelogParser.parse("## [1.0]\n### Added\n- Entry\n\n  ![late](x.mp4)")
        XCTAssertNil(releases.first?.sections.first?.entries.first?.media)
    }

    func testVersionComparison() {
        XCTAssertEqual(ChangelogVersion.compare("2.0", "2.0.0"), .orderedSame)
        XCTAssertEqual(ChangelogVersion.compare("2.0.1", "2.0"), .orderedDescending)
        XCTAssertEqual(ChangelogVersion.compare("2.0.9", "2.0.10"), .orderedAscending)
        XCTAssertEqual(ChangelogVersion.compare("1.7.17", "2.0"), .orderedAscending)
    }

    func testReleasesToPresentAfterUpdate() {
        let releases = ["2.0.3", "2.0.2", "2.0.1", "2.0", "1.7.17"].map {
            ChangelogRelease(version: $0, date: nil, sections: [])
        }
        func shown(current: String, lastSeen: String?) -> [String] {
            ChangelogVersion.releasesToPresent(releases, current: current, lastSeen: lastSeen).map(\.version)
        }
        XCTAssertEqual(shown(current: "2.0.3", lastSeen: "2.0"), ["2.0.3", "2.0.2", "2.0.1"])
        XCTAssertEqual(shown(current: "2.0.3", lastSeen: "2.0.3"), [])
        XCTAssertEqual(shown(current: "2.0.2", lastSeen: "1.7.17"), ["2.0.2", "2.0.1", "2.0"])
        XCTAssertEqual(shown(current: "2.0.3", lastSeen: nil), ["2.0.3"], "a fresh install sees only its own version")
        XCTAssertEqual(shown(current: "2.0", lastSeen: "2.0.3"), [], "downgrades show nothing")
        XCTAssertEqual(shown(current: "2.0.4", lastSeen: "2.0.3"), [], "a version without notes shows nothing")
    }

    func testHistoryHidesVersionsNewerThanTheInstalledOne() {
        let releases = ["2.0.3", "2.0.2", "2.0.1", "2.0", "1.7.17"].map {
            ChangelogRelease(version: $0, date: nil, sections: [])
        }
        func history(_ current: String) -> [String] {
            ChangelogVersion.history(releases, current: current).map(\.version)
        }
        XCTAssertEqual(history("2.0.3"), ["2.0.3", "2.0.2", "2.0.1", "2.0", "1.7.17"])
        XCTAssertEqual(history("2.0"), ["2.0", "1.7.17"], "a 2.0 build doesn't list 2.0.1–2.0.3")
        XCTAssertEqual(history("2.0.0"), ["2.0", "1.7.17"], "2.0 == 2.0.0")
        XCTAssertEqual(history("2.0.4"), ["2.0.3", "2.0.2", "2.0.1", "2.0", "1.7.17"], "a version without notes")
        XCTAssertEqual(history("1.0"), [])
        // The launch sheet and the history agree: nothing newer than the installed version on either.
        XCTAssertTrue(ChangelogVersion.releasesToPresent(releases, current: "2.0", lastSeen: "1.7.17")
            .allSatisfy { ChangelogVersion.compare($0.version, "2.0") != .orderedDescending })
    }

    func testLanguageFallback() {
        XCTAssertEqual(Changelog.languageCandidates("pt-BR"), ["pt-BR", "pt"])
        XCTAssertEqual(Changelog.languageCandidates("zh-Hans-CN"), ["zh-Hans-CN", "zh-Hans", "zh"])
        XCTAssertEqual(Changelog.languageCandidates("en-US"), [])
    }

    func testBundledChangelogParses() throws {
        let releases = Changelog.load(bundle: .main, preferredLanguages: ["en-US"])
        XCTAssertFalse(releases.isEmpty, "CHANGELOG.md must be in the app bundle")
        XCTAssertFalse(releases.contains { $0.version.lowercased() == "unreleased" })
        XCTAssertTrue(releases.allSatisfy { !$0.sections.isEmpty })
        for media in releases.flatMap(\.sections).flatMap(\.entries).compactMap(\.media) {
            XCTAssertNotNil(Changelog.mediaURL(media.path), "missing bundled media \(media.path)")
            XCTAssertFalse(media.alt.isEmpty)
        }
        // Newest first.
        for (newer, older) in zip(releases, releases.dropFirst()) {
            XCTAssertEqual(ChangelogVersion.compare(newer.version, older.version), .orderedDescending)
        }
    }
}
