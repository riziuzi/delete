package com.riziuzi.utho.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.riziuzi.utho.R
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store

/**
 * Quick Settings tile: swipe down, tap Utho to start studying (the plan's subject now, or the last one)
 * or to stop. Works from the lock screen too.
 */
class StudyTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        val store = Store.get(this)
        if (store.activeSession() != null) {
            endStudy(this)
        } else {
            beginStudy(this, subjectNow(this))
        }
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val active = Store.get(this).activeSession()
        val lang = Prefs(this).lang
        tile.state = if (active != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active != null) lang.t("Studying", "Padhai") else lang.t("Study", "Padhai")
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = active?.subject ?: lang.t("Tap to start ${subjectNow(this)}", "${subjectNow(this)} shuru karein")
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_study)
        tile.updateTile()
    }

    companion object {
        /** The plan block's subject now, else the last subject studied, else the first one. */
        fun subjectNow(ctx: Context): String {
            val p = Prefs(ctx)
            Plan.blockAt(Plan.blocks(ctx), System.currentTimeMillis())?.subject?.takeIf { it.isNotBlank() }?.let { return it }
            return Store.get(ctx).sessions.lastOrNull()?.subject ?: p.subjects.firstOrNull() ?: "General"
        }

        /** Android 13+: asks the user, in a system dialog, to add the tile. */
        fun askToAdd(ctx: Context, onResult: (Boolean) -> Unit) {
            if (Build.VERSION.SDK_INT < 33) return onResult(false)
            val sbm = ctx.getSystemService(StatusBarManager::class.java) ?: return onResult(false)
            runCatching {
                sbm.requestAddTileService(
                    ComponentName(ctx, StudyTileService::class.java),
                    "Utho",
                    Icon.createWithResource(ctx, R.drawable.ic_tile_study),
                    ctx.mainExecutor,
                ) { result -> onResult(result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) }
            }.onFailure { onResult(false) }
        }
    }
}
