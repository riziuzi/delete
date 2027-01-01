package com.riziuzi.bamboo.rest

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.focus.CheckIns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bamboo in Android's quick panel: On or Off with one tap, the same as the left side of the widget. */
class OffTile : TileService() {
    override fun onStartListening() = show()

    override fun onClick() {
        val app = applicationContext
        CheckIns.scope.launch {
            if (Rest.resting(app)) Rest.on(app) else Rest.off(app, Rest.morning(app))
            withContext(Dispatchers.Main) { show() }
        }
    }

    private fun show() {
        val t = qsTile ?: return
        val off = Rest.resting(this)
        t.state = if (off) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        t.label = "Bamboo"
        t.icon = Icon.createWithResource(this, R.drawable.ic_stat_bamboo)
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (off) "Off" else "On"
        t.contentDescription = if (off) "Bamboo is off. Tap to turn it on." else "Bamboo is on. Tap to turn it off until tomorrow."
        t.updateTile()
    }

    companion object {
        /** After On or Off in another place. */
        fun refresh(ctx: Context) { runCatching { requestListeningState(ctx, ComponentName(ctx, OffTile::class.java)) } }
    }
}
