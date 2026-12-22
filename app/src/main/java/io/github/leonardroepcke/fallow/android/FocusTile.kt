package io.github.leonardroepcke.fallow.android

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.quickStopRefusal

class FocusTile : TileService() {
    private val hub get() = (application as FallowApplication).hub

    override fun onStartListening() = show()

    override fun onClick() {
        val result = toggleFocus(hub)
        if (result is ChangeResult.Refused) Toast.makeText(this, result.reason, Toast.LENGTH_LONG).show()
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        val focus = hub.runtime.value.focus
        tile.state = if (focus == null) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = focus?.profile?.name ?: getString(R.string.tile_focus)
        tile.updateTile()
    }
}

fun toggleFocus(hub: RealHub): ChangeResult {
    val focus = hub.runtime.value.focus
    if (focus != null) return quickStopRefusal(focus)?.let(ChangeResult::Refused) ?: hub.stopFocus()
    val profile = hub.config.value.focusProfiles.firstOrNull() ?: return ChangeResult.Refused("No focus profile yet.")
    return hub.startFocus(profile)
}
