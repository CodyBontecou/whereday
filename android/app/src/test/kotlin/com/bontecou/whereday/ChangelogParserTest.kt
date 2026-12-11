package com.bontecou.whereday

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The same cases as the iOS IsoMeTests/ChangelogParserTests.swift. */
class ChangelogParserTest {
    private val sample="""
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
""".trimStart('\n')

    private fun entries(releases:List<ChangelogRelease>)=releases.flatMap {it.sections}.flatMap {it.entries}

    @Test fun parsesVersionsDatesAndSkipsUnreleased() {
        val releases=ChangelogParser.parse(sample)
        assertEquals(listOf("4.1.0","4.0.2","4.0.0"),releases.map {it.version})
        assertEquals(LocalDate.of(2026,11,30),releases[0].date)
        assertNull(releases[2].date)
        assertFalse(entries(releases).any {it.text.contains("Work in progress")})
        assertFalse(entries(releases).any {it.text.contains("Not a real entry")})
    }

    @Test fun sectionsAreOrderedAddedChangedFixedThenOthers() {
        val releases=ChangelogParser.parse(sample)
        assertEquals(listOf("Added","Changed","Fixed"),releases[0].sections.map {it.label})
        assertEquals(listOf(ChangelogSection.Kind.added,ChangelogSection.Kind.fixed,ChangelogSection.Kind.removed,ChangelogSection.Kind.security),releases[1].sections.map {it.kind})
        assertEquals("New Features is shown as Added","Added",releases[1].sections.first().label)
    }

    @Test fun cleansTextAndJoinsWrappedLines() {
        val releases=ChangelogParser.parse(sample)
        val added=releases[0].sections[0].entries
        assertEquals("Clinical records are back. See the guide and Settings.",added[0].text)
        assertEquals("A long entry that wraps onto a second line.",added[1].text)
        assertEquals("Faster exports.",releases[0].sections[1].entries[0].text)
        assertEquals("A fix.",releases[0].sections[2].entries[0].text)
        assertEquals("4.1.0/Added/0",added[0].id)
    }

    @Test fun parsesMediaFlagsAndInfersKind() {
        val releases=ChangelogParser.parse(sample)
        val video=releases[0].sections[0].entries[0].media!!
        assertEquals(ChangelogMedia.Kind.video,video.kind)
        assertEquals("changelog-media/4.1.0-clinical.mp4",video.path)
        assertEquals("Turning on Clinical Records",video.alt)
        assertTrue(video.collapsed)
        assertEquals(9.0/16.0,video.aspectRatio!!,0.0001)
        assertEquals("0:14",video.duration)
        assertNull(releases[0].sections[0].entries[1].media)

        val gif=releases[1].sections[0].entries[0].media!!
        assertEquals(ChangelogMedia.Kind.gif,gif.kind)
        assertFalse(gif.collapsed)
        assertNull(gif.aspectRatio)

        val image=releases[1].sections[0].entries[1].media!!
        assertEquals("only one media item per entry","First",image.alt)
        assertEquals(ChangelogMedia.Kind.image,image.kind)
        assertTrue(releases.any {it.hasMedia})
    }

    @Test fun malformedInputDoesNotCrash() {
        listOf("","## ","## [","## []","### Added\n- orphan","## [1.0] - not-a-date\n- no section\n  ![](\n  ![x](",
            "## [1.0]\n### Fixed\n-\n- \n  ![alt](path \"video aspect=0:0 duration=\")","## [1.0]\n### Added\n- x\n".repeat(200),
            "## [2.0]\r\n### Added\r\n- Windows line endings\r\n").forEach {ChangelogParser.parse(it)}
        val orphan=ChangelogParser.parse("## [1.0] - not-a-date\n- no section")
        assertEquals("no section",orphan.first().sections.first().entries.first().text)
        assertNull(orphan.first().date)
        val broken=ChangelogParser.parse("## [1.0]\n### Fixed\n- x\n  ![alt](path \"video aspect=0:0\")")
        assertNull(broken.first().sections.first().entries.first().media?.aspectRatio)
        assertEquals("Windows line endings",ChangelogParser.parse("## [2.0]\r\n### Added\r\n- Windows line endings\r\n").first().sections.first().entries.first().text)
    }

    @Test fun mediaMustSitDirectlyUnderItsBullet() {
        val releases=ChangelogParser.parse("## [1.0]\n### Added\n- Entry\n\n  ![late](x.mp4)")
        assertNull(releases.first().sections.first().entries.first().media)
    }

    @Test fun versionComparison() {
        assertEquals(0,ChangelogVersion.compare("2.0","2.0.0"))
        assertTrue(ChangelogVersion.compare("2.0.1","2.0")>0)
        assertTrue(ChangelogVersion.compare("2.0.9","2.0.10")<0)
        assertTrue(ChangelogVersion.compare("1.7.17","2.0")<0)
        assertEquals("a build suffix is ignored",0,ChangelogVersion.compare("2.0.3-mapqa","2.0.3"))
    }

    @Test fun releasesToPresentAfterUpdate() {
        val releases=listOf("2.0.3","2.0.2","2.0.1","2.0","1.7.17").map {ChangelogRelease(it,null,emptyList())}
        fun shown(current:String,lastSeen:String?)=ChangelogVersion.releasesToPresent(releases,current,lastSeen).map {it.version}
        assertEquals(listOf("2.0.3","2.0.2","2.0.1"),shown("2.0.3","2.0"))
        assertEquals(emptyList<String>(),shown("2.0.3","2.0.3"))
        assertEquals(listOf("2.0.2","2.0.1","2.0"),shown("2.0.2","1.7.17"))
        assertEquals("a fresh install sees only its own version",listOf("2.0.3"),shown("2.0.3",null))
        assertEquals("downgrades show nothing",emptyList<String>(),shown("2.0","2.0.3"))
        assertEquals("a version without notes shows nothing",emptyList<String>(),shown("2.0.4","2.0.3"))
    }

    @Test fun historyHidesVersionsNewerThanTheInstalledOne() {
        val releases=listOf("2.0.6","2.0.5","2.0.4","2.0.1","2.0.0").map {ChangelogRelease(it,null,emptyList())}
        fun history(current:String)=ChangelogVersion.history(releases,current).map {it.version}
        assertEquals(listOf("2.0.6","2.0.5","2.0.4","2.0.1","2.0.0"),history("2.0.6"))
        assertEquals("a build older than the changelog's newest entry",listOf("2.0.4","2.0.1","2.0.0"),history("2.0.4"))
        assertEquals("a version without its own entry",listOf("2.0.1","2.0.0"),history("2.0.3"))
        assertEquals("2.0 == 2.0.0",listOf("2.0.0"),history("2.0"))
        assertEquals("a build suffix is ignored",listOf("2.0.5","2.0.4","2.0.1","2.0.0"),history("2.0.5-mapqa"))
        assertEquals(emptyList<String>(),history("1.9"))
        // The launch sheet and the history agree: nothing newer than the installed version on either.
        assertTrue(ChangelogVersion.releasesToPresent(releases,"2.0.4","2.0.0").all {ChangelogVersion.compare(it.version,"2.0.4")<=0})
    }

    @Test fun languageFallback() {
        assertEquals(listOf("pt-BR","pt"),Changelog.languageCandidates("pt-BR"))
        assertEquals(listOf("zh-Hans-CN","zh-Hans","zh"),Changelog.languageCandidates("zh-Hans-CN"))
        assertEquals(emptyList<String>(),Changelog.languageCandidates("en-US"))
        val available=setOf("CHANGELOG.md","CHANGELOG.de.md","CHANGELOG.pt.md")
        assertEquals("CHANGELOG.de.md",Changelog.assetName(listOf("de-DE"),available))
        assertEquals("CHANGELOG.pt.md",Changelog.assetName(listOf("pt-BR"),available))
        assertEquals("English first wins over a later language","CHANGELOG.md",Changelog.assetName(listOf("en-US","de-DE"),available))
        assertEquals("CHANGELOG.md",Changelog.assetName(listOf("fr-FR"),available))
    }

    /** android/CHANGELOG.android.md, which the build copies into the assets (with only the media it references). */
    @Test fun androidChangelogParses() {
        val root=generateSequence(File("").absoluteFile) {it.parentFile}.first {File(it,"android/CHANGELOG.android.md").isFile && File(it,"IsoMe").isDirectory}
        val releases=ChangelogParser.parse(File(root,"android/CHANGELOG.android.md").readText())
        assertTrue(releases.isNotEmpty())
        assertFalse(releases.any {it.version.lowercase()=="unreleased"})
        assertTrue(releases.all {it.sections.isNotEmpty()})
        // Android versionNames are major.minor.patch.
        assertTrue(releases.all {it.version.matches(Regex("""\d+\.\d+\.\d+"""))})
        // The Play release workflow writes the new version's entry into this file before it builds, so newer
        // entries than the committed ones are expected here: check the committed history is present, not the exact list.
        val versions=releases.map {it.version}
        assertEquals("duplicate versions in $versions",versions.distinct(),versions)
        assertTrue("known releases missing from $versions",versions.containsAll(listOf("2.0.6","2.0.5","2.0.4","2.0.1","2.0.0")))
        assertEquals("2.0.0",versions.last())
        for(item in entries(releases).mapNotNull {it.media}) {
            assertTrue("missing media ${item.path}",File(root,"IsoMe/${item.path}").isFile)
            assertTrue(item.alt.isNotEmpty())
        }
        releases.zipWithNext().forEach {(newer,older)->assertTrue("${newer.version} before ${older.version}",ChangelogVersion.compare(newer.version,older.version)>0)}
        // An installed 2.0.5 never lists 2.0.6, on the launch sheet or in the history.
        assertEquals("2.0.5",ChangelogVersion.history(releases,"2.0.5").first().version)
        assertEquals(listOf("2.0.5","2.0.4"),ChangelogVersion.releasesToPresent(releases,"2.0.5","2.0.1").map {it.version})
    }
}
