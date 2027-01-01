package com.riziuzi.bamboo

import android.app.Instrumentation
import android.os.ParcelFileDescriptor
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.web.Choices

/** A phone on which every permission page was answered with "Allow", so a block starts without one in between. */
internal object ReadyPhone {
    private fun shell(instr: Instrumentation, line: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(line)).use { it.readBytes() }

    fun prepare(instr: Instrumentation) {
        val ctx = instr.targetContext
        // Opening by itself, and what Kuro needs in every block: seeing which app is open, and Do Not Disturb.
        shell(instr, "appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow")
        shell(instr, "appops set ${ctx.packageName} GET_USAGE_STATS allow")
        shell(instr, "cmd notification allow_dnd ${ctx.packageName}")
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until && !(AppGuard.allowed(ctx) && Quiet.allowed(ctx))) Thread.sleep(100)
        check(AppGuard.allowed(ctx)) { "usage access was not granted" }
        check(Quiet.allowed(ctx)) { "Do Not Disturb access was not granted" }
        // The blocks of these tests are started freely, and a free block has check-ins only if that was chosen in Settings.
        Choices.set(ctx, "voicefree", true)
    }
}
