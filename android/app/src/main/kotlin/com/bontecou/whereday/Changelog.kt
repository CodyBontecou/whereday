package com.bontecou.whereday

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

// The in-app changelog (What's new), read from the Android changelog (android/CHANGELOG.android.md). The build copies
// it, and only the media it references, into the assets as CHANGELOG.md (see app/build.gradle.kts,
// generateChangelogAssets). A Kotlin port of IsoMe/Utilities/Changelog.swift; keep the two parsers in step.

// MARK: Model

/** One shipped version from CHANGELOG.md. */
internal data class ChangelogRelease(val version:String,val date:LocalDate?,val sections:List<ChangelogSection>) {
    val hasMedia:Boolean get()=sections.any {section->section.entries.any {it.media!=null}}
}

internal data class ChangelogSection(val kind:Kind,val label:String,val entries:List<ChangelogEntry>) {
    /** Display order: Added, Changed, Fixed, then Removed and Security; anything else follows. */
    enum class Kind(val rank:Int) {added(0),changed(1),fixed(2),removed(3),security(4),other(5)}
}

/** [id] is stable within one file: "<version>/<section>/<index>". */
internal data class ChangelogEntry(val id:String,val text:String,val media:ChangelogMedia?)

internal data class ChangelogMedia(
    val kind:Kind,
    /** An asset path, e.g. `ReleaseNoteVideos/route-replay.mp4`. */
    val path:String,
    /** Alt text, used as the accessibility label. */
    val alt:String,
    /** The author's default: closed until the person opens it. */
    val collapsed:Boolean,
    /** Width / height, from `aspect=W:H`. */
    val aspectRatio:Double?,
    /** Display text such as `0:14`, from `duration=0:14`. */
    val duration:String?,
) {
    enum class Kind {image,gif,video}
}

// MARK: Parser

/**
 * Parses a Keep a Changelog file into releases, newest first as written. Pure and lenient: malformed input yields
 * fewer entries, never a crash. `## [Unreleased]` is skipped defensively; the bundled changelogs don't use it (the
 * next release's notes go under its own undated version heading, hidden until that versionName runs;
 * `scripts/check_changelog.py` enforces this in CI).
 */
internal object ChangelogParser {
    private class SectionDraft(val kind:ChangelogSection.Kind,val label:String,val entries:MutableList<ChangelogEntry> = mutableListOf())

    fun parse(markdown:String):List<ChangelogRelease> {
        val releases=mutableListOf<ChangelogRelease>()
        var version:String?=null
        var date:LocalDate?=null
        var skippingRelease=false
        var sections=mutableListOf<SectionDraft>()
        var currentSection:Int?=null
        var pendingText:String?=null
        var pendingMedia:ChangelogMedia?=null
        var pendingCanTakeMedia=false

        fun flushEntry() {
            val text=pendingText
            val release=version
            if(text!=null && release!=null) {
                val cleaned=cleanText(text)
                if(cleaned.isNotEmpty()) {
                    if(currentSection==null) {sections.add(SectionDraft(ChangelogSection.Kind.changed,"Changed"));currentSection=sections.lastIndex}
                    val section=sections[currentSection!!]
                    section.entries.add(ChangelogEntry("$release/${section.label}/${section.entries.size}",cleaned,pendingMedia))
                }
            }
            pendingText=null
            pendingMedia=null
        }

        fun flushRelease() {
            flushEntry()
            val release=version
            if(release!=null && !skippingRelease) {
                // Merge repeated headings, then order the sections.
                val merged=mutableListOf<SectionDraft>()
                for(section in sections) {
                    if(section.entries.isEmpty()) continue
                    val existing=merged.firstOrNull {it.kind==section.kind && (it.kind!=ChangelogSection.Kind.other || it.label==section.label)}
                    if(existing!=null) existing.entries.addAll(section.entries) else merged.add(SectionDraft(section.kind,section.label,section.entries.toMutableList()))
                }
                val ordered=merged.withIndex().sortedWith(compareBy({it.value.kind.rank},{it.index}))
                    .map {ChangelogSection(it.value.kind,it.value.label,it.value.entries.toList())}
                releases.add(ChangelogRelease(release,date,ordered))
            }
            version=null
            date=null
            sections=mutableListOf()
            currentSection=null
        }

        for(rawLine in markdown.replace("\r\n","\n").split("\n")) {
            val trimmed=rawLine.trim()

            // Headings start at column 0; an indented one is an example in a code block.
            if(rawLine.startsWith("## ")) {
                flushRelease()
                val heading=parseVersionHeading(trimmed.drop(3))
                if(heading==null) {skippingRelease=true;version=null;continue}
                skippingRelease=heading.first.lowercase()=="unreleased"
                version=heading.first
                date=heading.second
                continue
            }
            if(rawLine.startsWith("# ")) { // a new top-level title ends the current release
                flushRelease()
                skippingRelease=true
                continue
            }
            if(version==null || skippingRelease) continue

            if(rawLine.startsWith("### ")) {
                flushEntry()
                val label=trimmed.drop(4).trim()
                val kind=sectionKind(label)
                sections.add(SectionDraft(kind,displayLabel(kind,label)))
                currentSection=sections.lastIndex
                continue
            }

            val isIndented=rawLine.startsWith(" ") || rawLine.startsWith("\t")
            if(!isIndented && (trimmed.startsWith("- ") || trimmed.startsWith("* "))) {
                flushEntry()
                pendingText=trimmed.drop(2)
                pendingCanTakeMedia=true
                continue
            }
            if(trimmed.isEmpty()) {
                // A blank line ends the bullet; the media line must sit directly under it.
                pendingCanTakeMedia=false
                if(pendingText!=null) flushEntry()
                continue
            }
            if(pendingText==null) continue
            if(isIndented && trimmed.startsWith("![")) {
                if(pendingCanTakeMedia && pendingMedia==null) parseMedia(trimmed)?.let {pendingMedia=it}
                pendingCanTakeMedia=false
                continue
            }
            // A wrapped bullet: continue the same entry.
            if(isIndented) pendingText+=" $trimmed"
        }
        flushRelease()
        return releases
    }

    // MARK: Headings

    /** `[1.2.3] - 2026-11-30`, `1.2.3 - 2026-11-30`, `[1.2.3]` or `[Unreleased]`. */
    fun parseVersionHeading(heading:String):Pair<String,LocalDate?>? {
        var rest=heading.trim()
        val version:String
        if(rest.startsWith("[")) {
            val close=rest.indexOf(']')
            if(close<0) return null
            version=rest.substring(1,close).trim()
            rest=rest.substring(close+1)
            // `[1.2.3](compare-url)`
            if(rest.startsWith("(")) {val end=rest.indexOf(')');if(end>=0) rest=rest.substring(end+1)}
        } else {
            val parts=rest.split(" ",limit=2)
            version=parts.first()
            rest=if(parts.size>1) parts[1] else ""
        }
        if(version.isEmpty()) return null
        val dateText=rest.trim().trim('-','–','—',' ')
        val date=if(dateText.length>=10) runCatching {LocalDate.parse(dateText.take(10))}.getOrNull() else null
        return version to date
    }

    fun sectionKind(heading:String)=when(heading.lowercase()) {
        "added","new","new features","features"->ChangelogSection.Kind.added
        "changed","improved","improvements"->ChangelogSection.Kind.changed
        "fixed","fixes","bug fixes"->ChangelogSection.Kind.fixed
        "removed"->ChangelogSection.Kind.removed
        "security"->ChangelogSection.Kind.security
        else->ChangelogSection.Kind.other
    }

    private fun displayLabel(kind:ChangelogSection.Kind,heading:String)=when(kind) {
        ChangelogSection.Kind.added->"Added"
        ChangelogSection.Kind.changed->"Changed"
        ChangelogSection.Kind.fixed->"Fixed"
        ChangelogSection.Kind.removed->"Removed"
        ChangelogSection.Kind.security->"Security"
        ChangelogSection.Kind.other->heading
    }

    // MARK: Media

    /** `![alt](path "flags")`, flags space separated: `image|gif|video`, `collapsed`, `aspect=W:H`, `duration=M:SS`. */
    fun parseMedia(line:String):ChangelogMedia? {
        if(!line.startsWith("![")) return null
        val altEnd=line.indexOf("](")
        val close=line.lastIndexOf(')')
        if(altEnd<0 || close<0 || altEnd+2>close) return null
        val alt=line.substring(2,altEnd)
        val inside=line.substring(altEnd+2,close).trim()
        var path=inside
        var flags=emptyList<String>()
        val quote=inside.indexOf('"')
        if(quote>=0) {
            path=inside.substring(0,quote).trim()
            flags=inside.substring(quote+1).replace("\"","").split(" ").filter {it.isNotEmpty()}.map {it.lowercase()}
        }
        if(path.isEmpty()) return null
        var kind:ChangelogMedia.Kind?=null
        var collapsed=false
        var aspect:Double?=null
        var duration:String?=null
        for(flag in flags) {
            val explicit=ChangelogMedia.Kind.entries.firstOrNull {it.name==flag}
            when {
                explicit!=null->kind=explicit
                flag=="collapsed"->collapsed=true
                flag.startsWith("aspect=")->aspect=parseAspect(flag.removePrefix("aspect="))
                flag.startsWith("duration=")->duration=flag.removePrefix("duration=").ifEmpty {null}
            }
        }
        return ChangelogMedia(kind ?: inferKind(path),path,alt.trim(),collapsed,aspect,duration)
    }

    private fun parseAspect(text:String):Double? {
        val parts=text.split(':','/').filter {it.isNotEmpty()}
        if(parts.size==2) {
            val w=parts[0].toDoubleOrNull();val h=parts[1].toDoubleOrNull()
            if(w!=null && h!=null && w>0 && h>0) return w/h
        }
        if(parts.size==1) parts[0].toDoubleOrNull()?.takeIf {it>0}?.let {return it}
        return null
    }

    fun inferKind(path:String):ChangelogMedia.Kind {
        val name=path.substringAfterLast('/')
        val extension=if(name.contains('.')) name.substringAfterLast('.').lowercase() else ""
        return when(extension) {"mp4","mov","m4v"->ChangelogMedia.Kind.video;"gif"->ChangelogMedia.Kind.gif;else->ChangelogMedia.Kind.image}
    }

    // MARK: Text

    private val prReference=Regex("""\s*\((?:\[?#\d+\]?(?:\([^)]*\))?(?:,\s*)?)+\)""")
    private val markdownLink=Regex("""\[([^\]]*)\]\([^)]*\)""")
    private val emphasis=Regex("""(\*\*|__)(.+?)\1""")
    private val whitespace=Regex("""\s+""")

    /** Plain display text: PR/issue refs like ` (#452)` removed, links reduced to their text, inline code and bold markers dropped, whitespace collapsed. */
    fun cleanText(text:String):String=text
        .replace(prReference,"")
        .replace(markdownLink,"$1")
        .replace(emphasis,"$2")
        .replace("`","")
        .trim().split(whitespace).filter {it.isNotEmpty()}.joinToString(" ")
}

// MARK: Versions

internal object ChangelogVersion {
    /** Numeric, component-wise: 2.0 == 2.0.0 < 2.0.1 < 2.0.10. Non-numeric suffixes are ignored. */
    fun compare(lhs:String,rhs:String):Int {
        val a=components(lhs);val b=components(rhs)
        for(i in 0 until maxOf(a.size,b.size)) {
            val x=a.getOrElse(i) {0};val y=b.getOrElse(i) {0}
            if(x!=y) return x.compareTo(y)
        }
        return 0
    }

    private fun components(version:String)=version.split('.').map {part->part.takeWhile(Char::isDigit).toIntOrNull() ?: 0}

    /**
     * What to show after launch: every release newer than [lastSeen] up to [current]. With no recorded version (a fresh
     * install, or one that never saw the sheet) only the current version's notes, as on iOS.
     */
    fun releasesToPresent(releases:List<ChangelogRelease>,current:String,lastSeen:String?):List<ChangelogRelease> {
        if(lastSeen==null) return releases.filter {compare(it.version,current)==0}
        if(compare(lastSeen,current)>=0) return emptyList()
        return releases.filter {compare(it.version,lastSeen)>0 && compare(it.version,current)<=0}
    }

    /** The full history (Settings › What's new, Full changelog): every release up to [current], never a newer one. */
    fun history(releases:List<ChangelogRelease>,current:String):List<ChangelogRelease> =
        releases.filter {compare(it.version,current)<=0}
}

// MARK: Loading

internal object Changelog {
    /** The English file, plus optional `CHANGELOG.<lang>.md` translations next to it. */
    const val RESOURCE_NAME="CHANGELOG"

    @Volatile private var cached:Pair<String,List<ChangelogRelease>>?=null

    /** Bundled releases, newest first, in the person's preferred language when a translation ships, otherwise English. */
    fun load(context:Context):List<ChangelogRelease> {
        val locales=context.resources.configuration.locales
        val tags=(0 until locales.size()).map {locales[it].toLanguageTag()}
        val available=runCatching {context.assets.list("")?.toSet()}.getOrNull().orEmpty()
        val file=assetName(tags,available)
        cached?.let {(name,releases)->if(name==file) return releases}
        val text=runCatching {context.assets.open(file).bufferedReader().use {it.readText()}}.getOrNull() ?: return emptyList()
        return ChangelogParser.parse(text).also {cached=file to it}
    }

    /** The asset to read for these preferred languages (BCP 47 tags, most preferred first). */
    fun assetName(preferredLanguages:List<String>,available:Set<String>):String {
        for(language in preferredLanguages) {
            // English is the base file; a later language must not win over it.
            if(language.lowercase().startsWith("en")) break
            for(candidate in languageCandidates(language)) {
                val name="$RESOURCE_NAME.$candidate.md"
                if(name in available) return name
            }
        }
        return "$RESOURCE_NAME.md"
    }

    /** "pt-BR" → ["pt-BR", "pt"]; "zh-Hans-CN" → ["zh-Hans-CN", "zh-Hans", "zh"]. English uses the base file. */
    fun languageCandidates(identifier:String):List<String> {
        val parts=identifier.replace('_','-').split('-').filter {it.isNotEmpty()}
        val language=parts.firstOrNull() ?: return emptyList()
        if(language.lowercase()=="en") return emptyList()
        return (parts.size downTo 1).map {parts.take(it).joinToString("-")}
    }
}

// MARK: Persistence

/** What's new's saved state: the last version whose notes were shown, and the viewer's Media switch. */
internal class WhatsNewStore(private val preferences:SharedPreferences) {
    constructor(context:Context):this(context.getSharedPreferences(FILE,Context.MODE_PRIVATE))

    var lastSeenVersion:String?
        get()=preferences.getString(LAST_SEEN,null)
        set(value) {preferences.edit().apply {if(value==null) remove(LAST_SEEN) else putString(LAST_SEEN,value)}.apply()}

    /** The viewer's choice, or null to follow each entry's `collapsed` flag. */
    var mediaPreference:Boolean?
        get()=when(preferences.getString(MEDIA,null)) {"on"->true;"off"->false;else->null}
        set(value) {preferences.edit().apply {if(value==null) remove(MEDIA) else putString(MEDIA,if(value) "on" else "off")}.apply()}

    companion object {
        const val FILE="whats_new"
        /** Android's own last-seen key: the Android app had no What's new before this one. */
        const val LAST_SEEN="last_seen_version"
        const val MEDIA="media_preference"
    }
}
