package com.bontecou.whereday

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One underlined word in the Archive sentence; tapping it advances to the next choice. */
internal data class RecipeToken(val text:String,val tag:String,val onClick:()->Unit)

/**
 * The Archive board's "export as a sentence" (iOS `recipeSentence`): the localized template's %n$s slots become
 * tappable ink words on paper, with the hint and ALL OPTIONS beneath it.
 */
/** One piece of the flowing sentence: plain words, or a choice with any punctuation that follows it without a space. */
internal sealed interface SentencePiece {
    data class Word(val text:String):SentencePiece
    data class Choice(val token:RecipeToken,val trailing:String):SentencePiece
}

/** Splits a `%1$s` template into words and choices. Punctuation right after a choice stays with it, so it never wraps alone. */
internal fun sentencePieces(template:String,tokens:List<RecipeToken>):List<SentencePiece> {
    val pieces=mutableListOf<SentencePiece>()
    var cursor=0
    fun plain(text:String) {
        var rest=text
        val last=pieces.lastOrNull()
        if(last is SentencePiece.Choice && rest.isNotEmpty() && !rest.first().isWhitespace()) {
            val glued=rest.takeWhile {!it.isWhitespace()}
            pieces[pieces.lastIndex]=last.copy(trailing=last.trailing+glued)
            rest=rest.drop(glued.length)
        }
        rest.split(Regex("\\s+")).filter {it.isNotEmpty()}.forEach {pieces+=SentencePiece.Word(it)}
    }
    Regex("%(\\d+)\\\$s").findAll(template).forEach {match->
        plain(template.substring(cursor,match.range.first))
        val token=tokens.getOrNull(match.groupValues[1].toInt()-1)
        if(token==null) plain(match.value) else pieces+=SentencePiece.Choice(token,"")
        cursor=match.range.last+1
    }
    plain(template.substring(cursor))
    return pieces
}

/**
 * The Archive sentence (iOS `recipeSentence`). Each choice is its own button with its tag, so TalkBack offers every choice
 * and tests can reach it, the way iOS adds an accessibility action per choice.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ArchiveRecipeSentence(template:String,tokens:List<RecipeToken>,enabled:Boolean,onAllOptions:()->Unit,modifier:Modifier=Modifier) {
    val style=WdType.serifBody.copy(fontSize=27.sp,lineHeight=39.sp)
    val space=with(LocalDensity.current) {(style.fontSize*0.28f).toDp()}
    Column(modifier.fillMaxWidth().testTag("archive-recipe")) {
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(space)) {
            sentencePieces(template,tokens).forEach {piece->when(piece) {
                is SentencePiece.Word->Text(piece.text,style=style,color=wd.textPrimary)
                is SentencePiece.Choice->Row {
                    Text(piece.token.text,
                        Modifier.clickable(enabled=enabled,role=Role.Button,onClick=piece.token.onClick).testTag(piece.token.tag),
                        style=style.copy(textDecoration=TextDecoration.Underline),color=if(enabled) wd.inkRust else wd.textMuted)
                    if(piece.trailing.isNotEmpty()) Text(piece.trailing,style=style,color=wd.textPrimary)
                }
            }}
        }
        Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.archive_recipe_hint).uppercase(),Modifier.weight(1f),style=WdType.caption2.copy(fontSize=10.sp,letterSpacing=0.1.em),color=wd.textMuted)
            Text(stringResource(R.string.archive_all_options).uppercase(),
                Modifier.heightIn(min=44.dp).clickable(enabled=enabled,role=Role.Button,onClick=onAllOptions).padding(start=12.dp).wrapContentHeight().testTag("export-advanced"),
                style=WdType.caption2.copy(fontSize=10.sp,letterSpacing=0.1.em,fontWeight=FontWeight.SemiBold),color=if(enabled) wd.inkRust else wd.textMuted)
        }
    }
}

/** Saved recipe chips (iOS `recipeChips`): the loaded one is outlined in rust; long-press offers to delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun ArchiveRecipeChips(recipes:List<ArchiveRecipe>,current:ArchiveRecipe?,enabled:Boolean,apply:(ArchiveRecipe)->Unit,delete:(ArchiveRecipe)->Unit,save:()->Unit,modifier:Modifier=Modifier) {
    if(recipes.isEmpty() && current!=null) return
    val loaded=stringResource(R.string.archive_recipe_loaded)
    val deleteLabel=stringResource(R.string.archive_delete_recipe_confirm)
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=24.dp).testTag("archive-recipe-chips"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        recipes.forEach {recipe->
            val isCurrent=recipe.id==current?.id
            val shape=CircleShape
            Box(Modifier.heightIn(min=44.dp),contentAlignment=Alignment.Center) {
                Text(recipe.name,
                    Modifier.heightIn(min=36.dp).clip(shape).background(wd.card).border(1.dp,if(isCurrent) wd.inkRust else wd.border,shape)
                        .combinedClickable(enabled=enabled,role=Role.Button,onLongClick={delete(recipe)},onClick={apply(recipe)})
                        .semantics {if(isCurrent) stateDescription=loaded;customActions=listOf(CustomAccessibilityAction(deleteLabel) {delete(recipe);true})}
                        .padding(horizontal=12.dp).wrapContentHeight().testTag("archive-recipe-chip"),
                    style=MaterialTheme.typography.labelLarge,color=wd.textPrimary,maxLines=1)
            }
        }
        if(current==null) Box(Modifier.heightIn(min=44.dp),contentAlignment=Alignment.Center) {
            val shape=CircleShape
            Text(stringResource(R.string.archive_save_recipe_chip),
                Modifier.heightIn(min=36.dp).clip(shape).border(1.dp,wd.dialTick,shape).clickable(enabled=enabled,role=Role.Button,onClick=save)
                    .padding(horizontal=12.dp).wrapContentHeight().testTag("archive-recipe-save-chip"),
                style=MaterialTheme.typography.labelLarge,color=wd.textMuted,maxLines=1)
        }
    }
}

/** What the WHAT YOU'LL GET card counts; null fields are not part of the recipe's data. */
internal data class ArchiveOutcome(val visits:Long?,val points:Long?,val outings:Boolean)

/** WHAT YOU'LL GET (iOS `outcomeCard`): counts in the date range, the formats, and the first file name. */
@Composable internal fun ArchiveOutcomeCard(outcome:ArchiveOutcome?,sample:String?,formats:List<String>,enabled:Boolean,onClick:()->Unit,modifier:Modifier=Modifier) {
    val locale=LocalConfiguration.current.locales[0]
    val number=NumberFormat.getIntegerInstance(locale)
    val summary=outcome?.let {o->
        listOfNotNull(
            if(o.outings) stringResource(R.string.archive_outcome_outings) else null,
            o.visits?.let {pluralStringResource(R.plurals.archive_outcome_visits,it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),number.format(it))},
            o.points?.let {pluralStringResource(R.plurals.archive_outcome_points,it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),number.format(it))},
        ).joinToString(" · ")
    }
    val shape=RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(wd.card).border(1.dp,wd.border,shape).clickable(enabled=enabled,role=Role.Button,onClick=onClick)
        .padding(horizontal=16.dp,vertical=14.dp).testTag("archive-outcome"),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.export_redesign_section_preview).uppercase(),Modifier.weight(1f),style=WdType.caption2.copy(fontSize=10.sp,letterSpacing=0.14.em),color=wd.textMuted)
            Text(summary ?: "…",Modifier.testTag("archive-outcome-summary"),style=WdType.caption2,color=wd.textPrimary)
        }
        Text(formats.joinToString(" · "),style=WdType.caption,color=wd.textMuted)
        if(sample!=null) Text(sample,Modifier.testTag("archive-outcome-file"),style=WdType.caption,color=wd.textPrimary,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}

/** iOS `rangePhrase` for a selection's date bounds. */
@Composable internal fun archiveRangePhrase(options:com.bontecou.whereday.export.ExportOptions):String {
    val locale=LocalConfiguration.current.locales[0]
    val today=LocalDate.now(options.zone)
    fun day(value:LocalDate):String {
        val skeleton=if(value.year==today.year) "MMMd" else "yMMMd"
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale,skeleton),locale).format(value)
    }
    return when(val range=archiveRange(options)) {
        ArchiveRange.AllTime->stringResource(R.string.archive_range_all_time)
        is ArchiveRange.Since->stringResource(R.string.archive_range_since,day(range.first))
        is ArchiveRange.Through->stringResource(R.string.archive_range_through,day(range.last))
        is ArchiveRange.Day->when(range.day) {today->stringResource(R.string.archive_range_today);today.minusDays(1)->stringResource(R.string.archive_range_yesterday);else->day(range.day)}
        is ArchiveRange.Between->stringResource(R.string.archive_range_between,day(range.first),day(range.last))
    }
}

/** The last path segment of a saved document-tree folder, for "Files › name"; null without a folder. */
internal fun archiveFolderName(tree:String?):String? {
    if(tree.isNullOrBlank()) return null
    val document=runCatching {java.net.URLDecoder.decode(tree.substringAfterLast("/tree/",tree).substringBefore("/document/"),"UTF-8")}.getOrNull() ?: return null
    return document.substringAfterLast('/').substringAfterLast(':').ifBlank {null}
}

/** Protocol format names as people write them (GPX, GeoJSON, OwnTracks); these are product names, not translated. */
internal fun recipeFormatName(format:com.bontecou.whereday.export.ExportFormat)=when(format) {
    com.bontecou.whereday.export.ExportFormat.markdown->"Markdown"
    com.bontecou.whereday.export.ExportFormat.geojson->"GeoJSON"
    com.bontecou.whereday.export.ExportFormat.owntracks->"OwnTracks"
    com.bontecou.whereday.export.ExportFormat.overland->"Overland"
    else->format.name.uppercase(java.util.Locale.ROOT)
}
