package com.riziuzi.bamboo.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The 30-minute alarm went off: hand it to the focus service, which asks the question. */
class BoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val blockId = intent.getStringExtra(FocusService.EXTRA_BLOCK) ?: return
        val index = intent.getIntExtra(FocusService.EXTRA_INDEX, -1)
        if (index < 0) return
        FocusService.boundary(context, blockId, index)
    }

    companion object {
        const val ACTION = "com.riziuzi.bamboo.BOUNDARY"
    }
}
