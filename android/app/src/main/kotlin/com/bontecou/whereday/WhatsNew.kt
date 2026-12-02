package com.bontecou.whereday

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// What's new: the plain-text changelog sheet (android/CHANGELOG.android.md), as on iOS (IsoMe/Views/ReleaseNotes.swift).
// It opens once after an update with every version newer than the last one seen, up to the installed one, and from
// Settings › What's new with every version up to the installed one. The sheet's own copy is in res/values/whats_new.xml
// (translated through android/localization); the changelog text stays English unless CHANGELOG.android.<lang>.md ships.

/** The version the changelog compares against: the installed versionName, or a debug override. */
internal fun changelogAppVersion():String=WhatsNewDebug.versionOverride ?: BuildConfig.VERSION_NAME

/**
 * The sheet currently shown, if any. It is drawn by [WhatsNewHost] over the whole app inside the activity's own
 * composition (not a Dialog window, whose accessibility tree went stale on scroll in UI automation).
 */
internal object WhatsNewPresenter {
    class Presentation(val releases:List<ChangelogRelease>,val mode:WhatsNewMode,val onDismiss:()->Unit)
    val current=mutableStateOf<Presentation?>(null)
    fun show(releases:List<ChangelogRelease>,mode:WhatsNewMode,onDismiss:()->Unit={}) {current.value=Presentation(releases,mode,onDismiss)}
    fun dismiss() {val shown=current.value ?: return;current.value=null;shown.onDismiss()}
}

/** Shows the changelog for versions newer than the last seen one, then remembers it was seen. */
@Composable internal fun WhatsNewLauncher() {
    val context=LocalContext.current
    val request=WhatsNewDebug.generation.intValue
    LaunchedEffect(request) {
        val store=WhatsNewStore(context.applicationContext)
        val all=withContext(Dispatchers.IO) {Changelog.load(context.applicationContext)}
        val releases=ChangelogVersion.releasesToPresent(all,changelogAppVersion(),store.lastSeenVersion)
        if(releases.isNotEmpty() && WhatsNewPresenter.current.value?.mode!=WhatsNewMode.update)
            WhatsNewPresenter.show(releases,WhatsNewMode.update) {store.lastSeenVersion=changelogAppVersion()}
    }
}

/** Settings › What's new (and Support › Release notes): every version. */
internal fun showChangelogHistory(context:android.content.Context) {
    WhatsNewPresenter.show(ChangelogVersion.history(Changelog.load(context.applicationContext),changelogAppVersion()),WhatsNewMode.history)
}

internal enum class WhatsNewMode {
    /** Opened after an update: "Whereday updated / What's new", with Continue and Full changelog. */
    update,
    /** Opened from Settings: every version. */
    history,
}

/** Draws the presented sheet above everything else; place it last in the app's root Box. */
@Composable internal fun WhatsNewHost() {
    val shown=WhatsNewPresenter.current.value ?: return
    key(shown) {WhatsNewSheet(shown.releases,shown.mode,WhatsNewPresenter::dismiss)}
}

/** The full-screen sheet. Back and Continue both dismiss it (and record the version as seen after an update). */
@Composable internal fun WhatsNewSheet(releases:List<ChangelogRelease>,mode:WhatsNewMode,dismiss:()->Unit) {
    val context=LocalContext.current
    val version=changelogAppVersion()
    val all=remember(context,version) {ChangelogVersion.history(Changelog.load(context.applicationContext),version)}
    var showingAll by rememberSaveable {mutableStateOf(false)}
    BackHandler {if(showingAll) showingAll=false else dismiss()}
    // Swallows touches so nothing underneath reacts while the sheet is up.
    Box(Modifier.fillMaxSize().background(wd.card).pointerInput(Unit) {awaitPointerEventScope {while(true) awaitPointerEvent()}}
        // Tags become resource-ids for UI automation in debug and mapQa builds only.
        .semantics {testTagsAsResourceId=BuildConfig.DEBUG;isTraversalGroup=true}.testTag("whats-new-sheet")) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val appVersion=stringResource(R.string.whats_new_app_version,version)
            val changelog=stringResource(R.string.whats_new_changelog)
            if(showingAll) ChangelogPage(all,appVersion,changelog,onBack={showingAll=false})
            else ChangelogPage(releases,if(mode==WhatsNewMode.update) stringResource(R.string.whats_new_updated) else appVersion,
                if(mode==WhatsNewMode.update) stringResource(R.string.whats_new_title) else changelog,
                showsFullChangelogLink=mode==WhatsNewMode.update && all.size>releases.size,onFullChangelog={showingAll=true},onContinue=dismiss)
        }
    }
}

/** Header, versions and footer. Also the "Full changelog" destination (without a footer). */
@Composable private fun ChangelogPage(releases:List<ChangelogRelease>,caption:String,title:String,showsFullChangelogLink:Boolean=false,
    onFullChangelog:()->Unit={},onContinue:(()->Unit)?=null,onBack:(()->Unit)?=null) {
    val context=LocalContext.current
    val store=remember(context) {WhatsNewStore(context.applicationContext)}
    var mediaChoice by remember {mutableStateOf(store.mediaPreference)}
    var collapsedVersions by rememberSaveable {mutableStateOf(setOf<String>())}
    // Per-item choices; cleared whenever the Media switch is flipped.
    var mediaOverrides by remember {mutableStateOf(mapOf<String,Boolean>())}
    val hasMedia=releases.any {it.hasMedia}
    val mediaOn=mediaChoice ?: releases.any {release->release.sections.any {section->section.entries.any {it.media?.collapsed==false}}}
    Column(Modifier.fillMaxSize()) {
        if(onBack!=null) Row(Modifier.fillMaxWidth().padding(horizontal=8.dp).padding(top=4.dp)) {
            TextButton(onBack,Modifier.testTag("whats-new-back"),colors=ButtonDefaults.textButtonColors(contentColor=ChangelogColors.accentText())) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,null,Modifier.size(20.dp))
                Text(stringResource(R.string.whats_new_title),fontSize=15.sp)
            }
        }
        // Header
        Row(Modifier.fillMaxWidth().padding(start=24.dp,end=24.dp,top=if(onBack!=null) 4.dp else 20.dp,bottom=16.dp),verticalAlignment=Alignment.Bottom,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(caption,fontFamily=FontFamily.Monospace,fontSize=13.sp,color=wd.textMuted)
                Text(title,Modifier.semantics {heading()}.testTag("whats-new-title"),fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,fontSize=28.sp,lineHeight=34.sp,color=wd.textPrimary)
            }
            val showMedia=stringResource(R.string.whats_new_show_media)
            if(hasMedia) Row(Modifier.heightIn(min=48.dp).toggleable(mediaOn,role=Role.Switch) {isOn->
                    mediaChoice=isOn;store.mediaPreference=isOn;mediaOverrides=emptyMap()
                }.semantics {contentDescription=showMedia}.testTag("whats-new-media-switch"),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.whats_new_media),Modifier.clearAndSetSemantics {},fontFamily=FontFamily.Monospace,fontSize=13.sp,color=wd.textMuted)
                Switch(mediaOn,null,colors=SwitchDefaults.colors(checkedTrackColor=ChangelogColors.accentFill,checkedBorderColor=ChangelogColors.accentFill,
                    checkedThumbColor=Color.White,uncheckedTrackColor=wd.containerHighest,uncheckedBorderColor=wd.border,uncheckedThumbColor=wd.textMuted))
            }
        }
        HorizontalDivider(color=wd.border)
        LazyColumn(Modifier.weight(1f).testTag("whats-new-list"),contentPadding=PaddingValues(start=24.dp,end=24.dp,top=8.dp,bottom=24.dp)) {
            items(releases,key={it.version}) {release->
                val open=release.version !in collapsedVersions
                VersionView(release,open,{collapsedVersions=if(open) collapsedVersions+release.version else collapsedVersions-release.version}) {entry,media->
                    val mediaOpen=mediaOverrides[entry.id] ?: mediaChoice ?: !media.collapsed
                    MediaView(entry.id,media,mediaOpen) {mediaOverrides=mediaOverrides+(entry.id to !mediaOpen)}
                }
            }
        }
        if(onContinue!=null) {
            HorizontalDivider(color=wd.border)
            Column(Modifier.fillMaxWidth().padding(start=24.dp,end=24.dp,top=12.dp,bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Button(onContinue,Modifier.fillMaxWidth().height(50.dp).testTag("whats-new-continue"),shape=RoundedCornerShape(12.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=ChangelogColors.accentFill,contentColor=Color.White)) {
                    Text(stringResource(R.string.common_continue),fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                }
                if(showsFullChangelogLink) TextButton(onFullChangelog,Modifier.heightIn(min=44.dp).testTag("whats-new-full-changelog"),
                    colors=ButtonDefaults.textButtonColors(contentColor=ChangelogColors.accentText())) {Text(stringResource(R.string.whats_new_full_changelog),fontSize=15.sp)}
            }
        }
    }
}

@Composable private fun VersionView(release:ChangelogRelease,open:Boolean,toggle:()->Unit,media:@Composable (ChangelogEntry,ChangelogMedia)->Unit) {
    val date=release.date?.let(ChangelogDate::format)
    val action=stringResource(if(open) R.string.whats_new_collapse_version else R.string.whats_new_expand_version)
    val label=if(date!=null) stringResource(R.string.whats_new_version_dated,release.version,date) else stringResource(R.string.whats_new_version,release.version)
    val state=stringResource(if(open) R.string.whats_new_expanded else R.string.whats_new_collapsed)
    Column(Modifier.fillMaxWidth().padding(top=16.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        // The tag goes before clearAndSetSemantics, which would otherwise drop it.
        Row(Modifier.fillMaxWidth().heightIn(min=40.dp).testTag("whats-new-version-${release.version}")
            .clickable(role=Role.Button,onClickLabel=action,onClick=toggle)
            .clearAndSetSemantics {
                contentDescription=label
                stateDescription=state
                heading();role=Role.Button
                onClick(action) {toggle();true}
            },
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(release.version,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,fontSize=17.sp,color=wd.textPrimary)
            if(date!=null) Text(date,fontFamily=FontFamily.Monospace,fontSize=13.sp,color=wd.textMuted)
            Spacer(Modifier.weight(1f))
            Text(if(open) "[-]" else "[+]",fontFamily=FontFamily.Monospace,fontSize=13.sp,color=wd.textMuted)
        }
        if(open) release.sections.forEach {section->
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(section.label.uppercase(),Modifier.semantics {heading();contentDescription=section.label},fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,
                    fontSize=12.sp,letterSpacing=1.sp,color=ChangelogColors.section(section.kind))
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    section.entries.forEach {entry->
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Text("-",Modifier.clearAndSetSemantics {},fontFamily=FontFamily.Monospace,fontSize=15.sp,lineHeight=21.sp,color=wd.textMuted)
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text(entry.text,fontSize=15.sp,lineHeight=21.sp,color=wd.textPrimary)
                                entry.media?.let {media(entry,it)}
                            }
                        }
                    }
                }
            }
        }
    }
}

// MARK: Media

@Composable private fun MediaView(entryId:String,media:ChangelogMedia,open:Boolean,toggle:()->Unit) {
    val action=stringResource(when(media.kind) {
        ChangelogMedia.Kind.video->if(open) R.string.whats_new_hide_video else R.string.whats_new_show_video
        ChangelogMedia.Kind.gif->if(open) R.string.whats_new_hide_gif else R.string.whats_new_show_gif
        ChangelogMedia.Kind.image->if(open) R.string.whats_new_hide_image else R.string.whats_new_show_image
    })
    val label=media.duration?.takeUnless {open}?.let {stringResource(R.string.whats_new_media_duration,action,it)} ?: action
    val described=stringResource(R.string.whats_new_media_described,action,media.alt)
    val state=stringResource(if(open) R.string.whats_new_expanded else R.string.whats_new_collapsed)
    val accent=ChangelogColors.accentText()
    Row(Modifier.heightIn(min=36.dp).clickable(role=Role.Button,onClick=toggle)
        .semantics(mergeDescendants=true) {contentDescription=described;stateDescription=state}
        .testTag("whats-new-media-toggle-${changelogTagId(entryId)}"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(16.dp).rotate(if(open) 90f else 0f),tint=accent)
        Text(label,Modifier.clearAndSetSemantics {},fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Medium,fontSize=13.sp,color=accent)
    }
    if(open) ChangelogMediaBox(media,"whats-new-media-${changelogTagId(entryId)}",Modifier.padding(top=4.dp,bottom=2.dp))
}

/** Entry ids ("1.7.17/Added/0") as resource-id safe tags ("1.7.17-Added-0"): a "/" reads as a package qualifier in UI automation. */
internal fun changelogTagId(entryId:String)=entryId.replace('/','-')

/** Keeps the media's aspect ratio, at most 300dp tall, with a type badge. */
@Composable private fun ChangelogMediaBox(media:ChangelogMedia,tag:String,modifier:Modifier=Modifier) {
    val aspect=(media.aspectRatio ?: (16.0/9.0)).toFloat()
    val badge=when(media.kind) {
        ChangelogMedia.Kind.video->stringResource(R.string.whats_new_badge_video).let {video->media.duration?.let {"$video $it"} ?: video}
        ChangelogMedia.Kind.gif->"GIF"
        ChangelogMedia.Kind.image->stringResource(R.string.whats_new_badge_image)
    }
    val shape=RoundedCornerShape(10.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width=minOf(maxWidth,300.dp*aspect)
        Box(Modifier.size(width,width/aspect).clip(shape).background(wd.surface).border(1.dp,wd.border,shape)) {
            when(media.kind) {
                ChangelogMedia.Kind.video,ChangelogMedia.Kind.gif->ChangelogVideo(media.path,media.alt,tag,loopsSilently=media.kind==ChangelogMedia.Kind.gif)
                ChangelogMedia.Kind.image->ChangelogImage(media.path,media.alt,tag)
            }
            Text(badge,Modifier.padding(8.dp).clip(RoundedCornerShape(4.dp)).background(wd.textPrimary).padding(horizontal=6.dp,vertical=2.dp).clearAndSetSemantics {},
                fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,fontSize=11.sp,letterSpacing=0.4.sp,color=wd.card)
        }
    }
}

@Composable private fun ChangelogImage(path:String,alt:String,tag:String) {
    val context=LocalContext.current
    val bitmap=remember(path) {runCatching {context.assets.open(path).use {android.graphics.BitmapFactory.decodeStream(it)}}.getOrNull()}
    if(bitmap!=null) androidx.compose.foundation.Image(bitmap.asImageBitmap(),alt,Modifier.fillMaxSize().testTag(tag))
}

/**
 * Inline player on a TextureView: a muted autoplay loop (unless animations are off, Android's reduce motion); a tap
 * plays or pauses, and a video's first tap turns the sound on. GIF-tagged clips stay muted.
 */
@Composable private fun ChangelogVideo(path:String,alt:String,tag:String,loopsSilently:Boolean) {
    val context=LocalContext.current
    val autoplay=remember {ValueAnimator.areAnimatorsEnabled()}
    var playing by remember(path) {mutableStateOf(false)}
    val player=remember(path) {
        MediaPlayer().apply {
            runCatching {
                context.assets.openFd(path).use {setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                isLooping=true
                setVolume(0f,0f)
                setOnPreparedListener {if(autoplay) {it.start();playing=true}}
                setOnErrorListener {_,_,_->playing=false;true}
                prepareAsync()
            }
        }
    }
    DisposableEffect(player) {onDispose {player.release()}}
    fun toggle() {
        runCatching {
            if(playing) player.pause() else {if(!loopsSilently) player.setVolume(1f,1f);player.start()}
            playing=!playing
        }
    }
    val playback=stringResource(if(playing) R.string.whats_new_pause else R.string.whats_new_play)
    Box(Modifier.fillMaxSize().testTag(tag).clickable(role=Role.Button,onClickLabel=playback) {toggle()}
        .clearAndSetSemantics {contentDescription=alt;role=Role.Button;onClick(playback) {toggle();true}},contentAlignment=Alignment.Center) {
        AndroidView({TextureView(it).apply {
            surfaceTextureListener=object:TextureView.SurfaceTextureListener {
                var surface:Surface?=null
                override fun onSurfaceTextureAvailable(texture:SurfaceTexture,width:Int,height:Int) {surface=Surface(texture);runCatching {player.setSurface(surface)}}
                override fun onSurfaceTextureSizeChanged(texture:SurfaceTexture,width:Int,height:Int)=Unit
                override fun onSurfaceTextureDestroyed(texture:SurfaceTexture):Boolean {runCatching {player.setSurface(null)};surface?.release();surface=null;return true}
                override fun onSurfaceTextureUpdated(texture:SurfaceTexture)=Unit
            }
        }},Modifier.fillMaxSize())
        if(!playing) Box(Modifier.size(52.dp).clip(CircleShape).background(wd.textPrimary),contentAlignment=Alignment.Center) {
            Icon(Icons.Filled.PlayArrow,null,Modifier.size(28.dp),tint=wd.card)
        }
    }
}

// MARK: Style

internal object ChangelogColors {
    /** Whereday blue (#4170FB) darkened so white Continue text passes 4.5:1. */
    val accentFill=Color(0xFF3563E9)
    /** Accent text: the fill in light mode; mixed 45% toward white in dark mode to keep 4.5:1 on the dark card. */
    @Composable fun accentText()=if(wd.dark) Color(0xFF90A9F3) else accentFill
    @Composable fun section(kind:ChangelogSection.Kind)=when(kind) {
        ChangelogSection.Kind.added->accentText()
        ChangelogSection.Kind.fixed->if(wd.dark) Color(0xFFF0A35E) else Color(0xFFB4500A)
        else->wd.textMuted
    }
}

internal object ChangelogDate {
    /** "Nov 21, 2026" in the person's locale. */
    fun format(date:java.time.LocalDate):String=date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

// MARK: Debug hooks

/**
 * Debug-build hooks for QA, mirroring the iOS launch arguments (`-Notelet.LatestSeenAppVersion`, `--show-whats-new`,
 * `-appAppearance`). Send them as intent extras or as a deep link; release builds ignore both:
 *   adb shell am start -n com.bontecou.whereday/.MainActivity --es whereday.debug.whatsNewLastSeen 1.6.2 --es whereday.debug.appVersion 2.0.3 --es whereday.debug.appearance dark
 *   whereday://debug-whats-new?lastSeen=1.6.2&version=2.0.3&appearance=dark   (debug manifest only)
 * lastSeen sets the stored last-seen version (`none` clears it) and resets the Media switch, then re-checks What's new;
 * version stands in for the installed versionName (`none` clears it); appearance forces light or dark (`system` clears it)
 * without changing the saved Appearance setting. Overrides last until the process ends.
 */
internal object WhatsNewDebug {
    const val EXTRA_LAST_SEEN="whereday.debug.whatsNewLastSeen"
    const val EXTRA_VERSION="whereday.debug.appVersion"
    const val EXTRA_APPEARANCE="whereday.debug.appearance"
    const val DEEP_LINK_HOST="debug-whats-new"

    @Volatile var versionOverride:String?=null; private set
    val appearance=mutableStateOf<String?>(null)
    /** Bumped by a debug request so the launcher checks again. */
    val generation=mutableIntStateOf(0)

    /** True when [intent] was a debug What's new request (handled here). */
    fun handle(context:android.content.Context,intent:Intent?,debug:Boolean=BuildConfig.DEBUG):Boolean {
        if(!debug || intent==null) return false
        val uri:Uri?=intent.data?.takeIf {it.scheme in setOf("whereday","isome") && it.host==DEEP_LINK_HOST}
        fun value(extra:String,query:String)=intent.getStringExtra(extra) ?: uri?.getQueryParameter(query)
        val lastSeen=value(EXTRA_LAST_SEEN,"lastSeen")
        val version=value(EXTRA_VERSION,"version")
        val look=value(EXTRA_APPEARANCE,"appearance")
        if(lastSeen==null && version==null && look==null) return uri!=null
        version?.let {versionOverride=it.takeUnless {v->v=="none"}}
        look?.let {appearance.value=it.takeIf {v->v=="light" || v=="dark"}}
        if(lastSeen!=null) {
            val store=WhatsNewStore(context.applicationContext)
            store.lastSeenVersion=lastSeen.takeUnless {it=="none"}
            store.mediaPreference=null
        }
        if(lastSeen!=null || version!=null) generation.intValue++
        return true
    }
}
