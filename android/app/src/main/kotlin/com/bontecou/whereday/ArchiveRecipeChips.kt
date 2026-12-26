package com.bontecou.whereday

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bontecou.whereday.export.ExportRecipe
import java.text.NumberFormat

/** Saved export setups above the Archive sentence: tap loads one, long-press deletes it, "+ Save this" keeps an unsaved one. */
@Composable internal fun ArchiveRecipeChips(recipes:List<ExportRecipe>,currentId:String?,suggestedName:String,enabled:Boolean,
    onApply:(ExportRecipe)->Unit,onSave:(String)->Unit,onDelete:(ExportRecipe)->Unit,modifier:Modifier=Modifier) {
    var naming by rememberSaveable {mutableStateOf(false)}
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=16.dp).testTag("archive-recipes"),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        recipes.forEach {recipe->key(recipe.id) {
            RecipeChip(recipe.name,recipe.id==currentId,enabled,onApply={onApply(recipe)},onDelete={onDelete(recipe)})
        }}
        if(currentId==null) {
            val label=stringResource(R.string.archive_recipes_save_label)
            val line=wd.outline
            Box(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled=enabled,role=Role.Button) {naming=true}
                .semantics {contentDescription=label}.testTag("archive-recipe-save"),contentAlignment=Alignment.Center) {
                Box(Modifier.heightIn(min=32.dp).drawBehind {
                    val stroke=1.dp.toPx()
                    drawRoundRect(line,Offset(stroke/2,stroke/2),Size(size.width-stroke,size.height-stroke),CornerRadius(8.dp.toPx()),
                        Stroke(stroke,pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx()))))
                }.padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
                    Text(stringResource(R.string.archive_recipes_save),Modifier.clearAndSetSemantics {},style=MaterialTheme.typography.labelLarge,color=wd.textMuted,maxLines=1)
                }
            }
        }
    }
    if(naming) SaveRecipeDialog(suggestedName,full=recipes.size>=ExportRecipe.MAX_COUNT,enabled=enabled,dismiss={naming=false}) {naming=false;onSave(it)}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun RecipeChip(name:String,current:Boolean,enabled:Boolean,onApply:()->Unit,onDelete:()->Unit) {
    var menu by remember {mutableStateOf(false)}
    val delete=stringResource(R.string.archive_recipes_delete)
    val touch=remember {MutableInteractionSource()}
    val shape=RoundedCornerShape(8.dp)
    Box {
        Box(Modifier.heightIn(min=48.dp).combinedClickable(touch,indication=null,enabled=enabled,role=Role.Button,onLongClickLabel=delete,onLongClick={menu=true},onClick=onApply)
            .semantics {
                selected=current
                if(enabled) customActions=listOf(CustomAccessibilityAction(delete) {onDelete();true})
            }.testTag("archive-recipe-chip"),contentAlignment=Alignment.Center) {
            Box(Modifier.heightIn(min=32.dp).widthIn(max=260.dp).clip(shape).background(if(current) wd.secondaryContainer else Color.Transparent)
                .border(1.dp,if(current) wd.inkRust else wd.outline.copy(alpha=if(enabled) 1f else 0.5f),shape)
                .indication(touch,ripple()).padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
                Text(name,style=MaterialTheme.typography.labelLarge.copy(fontWeight=FontWeight.Medium),maxLines=1,overflow=TextOverflow.Ellipsis,
                    color=when {!enabled->wd.textMuted;current->wd.onSecondaryContainer;else->wd.textPrimary})
            }
        }
        WorkspaceDropdownMenu(menu,{menu=false}) {
            DropdownMenuItem(text={Text(delete,style=MaterialTheme.typography.bodyLarge,color=wd.inkRust)},onClick={menu=false;onDelete()},enabled=enabled,modifier=Modifier.semantics {testTagsAsResourceId=true}.testTag("archive-recipe-delete"))
        }
    }
}

@Composable private fun SaveRecipeDialog(suggested:String,full:Boolean,enabled:Boolean,dismiss:()->Unit,save:(String)->Unit) {
    var name by rememberSaveable {mutableStateOf(suggested.take(ExportRecipe.MAX_NAME_LENGTH))}
    WorkspaceAlertDialog(onDismissRequest=dismiss,title={Text(stringResource(R.string.archive_recipes_save_title))},text={
        Column(Modifier.semantics {testTagsAsResourceId=true}.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(full) {
                val number=NumberFormat.getIntegerInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                Text(stringResource(R.string.archive_recipes_full,number.format(ExportRecipe.MAX_COUNT)),Modifier.testTag("archive-recipes-full"))
            } else {
                Text(stringResource(R.string.archive_recipes_save_body))
                OutlinedTextField(name,{name=it.take(ExportRecipe.MAX_NAME_LENGTH)},Modifier.fillMaxWidth().testTag("archive-recipe-name"),label={Text(stringResource(R.string.visit_name))},
                    singleLine=true,colors=wdTextFieldColors(),shape=RoundedCornerShape(10.dp))
            }
        }
    },confirmButton={
        TextButton({save(name.trim())},Modifier.semantics {testTagsAsResourceId=true}.testTag("archive-recipe-name-save"),enabled=enabled && !full && name.isNotBlank()) {Text(stringResource(R.string.visit_save))}
    },dismissButton={TextButton(dismiss) {Text(stringResource(R.string.visit_cancel))}})
}
