package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.AlbumRow
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.model.LocalWorld

/** The album, a page of its own over whichever tab is open: a row for every pet met, with its
 *  picture at each stage. One of them can be the app's face, at the top left of every tab.
 *  Opened from the Collection's heading and from the face itself. */
@Composable
fun AlbumScreen() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val close = { model.showAlbum = false }
    SheetScreen(title = lang.t("game.album"), onClose = close, actionLabel = lang.t("common.done"), onAction = close) {
        val album = world.game.album
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 40.dp)) {
            if (album.isEmpty()) {
                EmptyNote(lang.t("game.albumEmpty"))
                return@Column
            }
            // The face as it is now, so a tap below shows what it did; and which of its two
            // modes it is in, so "nothing is ringed" reads as "the plain egg".
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(60.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { PixelImage(world.faceSprite, 56.dp) }
                Text(lang.t(if (world.game.icon != null) "game.pinHint" else "game.following"), Modifier.weight(1f), style = p.ui(13).copy(color = p.mutedColor))
            }
            for (row in album) AlbumPet(row)
        }
    }
}

/** One pet's row: the stages it has reached, then the ones to come. */
@Composable
private fun AlbumPet(row: AlbumRow) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.fillMaxWidth().hairline(p).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(world.creatureName(row.species, lang), style = p.pixel(13, FontWeight.SemiBold).copy(color = p.mutedColor))
            TierBadge(row.tier, 14.dp)
        }
        // Four squares, sharing the width.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (stage in Stage.entries) {
                if (stage in row.stages) {
                    val pinned = world.game.isPinned(row.species, stage)
                    // Tapping the one that is the face clears it, or the plain egg would be
                    // unreachable once anything was chosen.
                    Box(
                        Modifier.weight(1f).pixelCard(p, on = pinned).aspectRatio(1f)
                            .clickable(role = Role.Button) { if (pinned) model.unpin() else model.pin(row.species, stage) }
                            .semantics {
                                selected = pinned
                                contentDescription = "${world.creatureName(row.species, lang)} · ${lang.t("stage.${stage.raw}")}"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        PixelImage(Sprites.sprite(row.species, stage), 56.dp, fit = PixelFit.CANVAS)
                    }
                } else {
                    // Not reached yet: its shape, greyed out. Not for an egg, whose pet is a
                    // secret until it hatches.
                    Box(Modifier.weight(1f).pixelCard(p).aspectRatio(1f).alpha(0.45f).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                        if (row.stages.size > 1) {
                            PixelImage(Sprites.sprite(row.species, stage).silhouette, 56.dp, fit = PixelFit.CANVAS, tint = p.muted)
                        } else {
                            Text("?", style = p.pixel(22, FontWeight.SemiBold).copy(color = p.mutedColor))
                        }
                    }
                }
            }
        }
    }
}
