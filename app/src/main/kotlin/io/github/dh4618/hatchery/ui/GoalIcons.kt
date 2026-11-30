package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PedalBike
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The icons a goal can wear. The id is what is stored on the goal — the same ids the iOS app
// stores — so these strings are permanent. The name a person sees is in the strings, as
// goalIcon.<id>.

data class GoalIcon(val id: String, val vector: ImageVector)

object GoalIcons {
    val all = listOf(
        GoalIcon("dumbbell", Icons.Outlined.FitnessCenter),
        GoalIcon("book", Icons.Outlined.Book),
        GoalIcon("heart", Icons.Outlined.FavoriteBorder),
        GoalIcon("sparkles", Icons.Outlined.AutoAwesome),
        GoalIcon("coffee", Icons.Outlined.LocalCafe),
        GoalIcon("music", Icons.Outlined.MusicNote),
        GoalIcon("leaf", Icons.Outlined.Eco),
        GoalIcon("code", Icons.Outlined.Code),
        GoalIcon("wallet", Icons.Outlined.CreditCard),
        GoalIcon("bed", Icons.Outlined.Bed),
        GoalIcon("bike", Icons.Outlined.PedalBike),
        GoalIcon("camera", Icons.Outlined.PhotoCamera),
        GoalIcon("paw", Icons.Outlined.Pets),
        GoalIcon("food", Icons.Outlined.Restaurant),
        GoalIcon("brain", Icons.Outlined.Psychology),
        GoalIcon("sun", Icons.Outlined.WbSunny),
    )

    /** The picture for a stored icon id; null for none, or for one this version does not
     *  know, so the goal keeps its plain dot. */
    fun vector(id: String?): ImageVector? = id?.let { i -> all.firstOrNull { it.id == i }?.vector }
}

/** A goal's mark: its icon if it has one, else a dot in its colour. */
@Composable
fun GoalMark(icon: String?, color: Color, size: Dp = 15.dp, dot: Dp = 8.dp, modifier: Modifier = Modifier) {
    val vector = GoalIcons.vector(icon)
    if (vector != null) {
        Icon(vector, contentDescription = null, tint = color, modifier = modifier.size(size))
    } else {
        Box(modifier.size(dot).background(color, CircleShape))
    }
}
