package com.bontecou.whereday

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.bontecou.whereday.domain.SavedPlaceKind

internal fun SavedPlaceKind?.icon():ImageVector=when(this) {
    SavedPlaceKind.home->Icons.Outlined.Home;SavedPlaceKind.work->Icons.Outlined.Work;SavedPlaceKind.cafe->Icons.Outlined.Coffee
    SavedPlaceKind.gym->Icons.Outlined.FitnessCenter;SavedPlaceKind.other,null->Icons.Outlined.Place
}
internal val SavedPlaceKind.label:Int get()=when(this) {
    SavedPlaceKind.home->R.string.saved_kind_home;SavedPlaceKind.work->R.string.saved_kind_work;SavedPlaceKind.cafe->R.string.saved_kind_cafe
    SavedPlaceKind.gym->R.string.saved_kind_gym;SavedPlaceKind.other->R.string.saved_kind_other
}
