package com.riziuzi.bamboo

import android.app.Application
import com.google.mlkit.genai.common.FeatureStatus
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.voice.SilentVoice
import com.riziuzi.bamboo.voice.VoiceLang
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class BambooApp : Application() {
    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        // The alarm after a restart in the night runs before the phone is unlocked, when no data is readable yet.
        if (com.riziuzi.bamboo.sleep.LockedWake.ownProcess() || !com.riziuzi.bamboo.sleep.LockedWake.unlocked(this)) return
        // First, so a crash anywhere later is written down for Test to show.
        com.riziuzi.bamboo.core.CrashLog.install(this)
        com.riziuzi.bamboo.web.Choices.hideTests(this)
        com.riziuzi.bamboo.sleep.AlarmGuard.watch(this)
        Notifications.ensureChannels(this)
        // The silent on-device speech model is fetched once in the background, so voice checks need no sound
        // from the phone's speech service. Until it is there, the phone's own recogniser is used.
        scope.launch {
            val lang = com.riziuzi.bamboo.voice.VoiceSettings.lang(this@BambooApp)
            if (SilentVoice.mlKitStatus(lang) == FeatureStatus.DOWNLOADABLE) {
                SilentVoice.download(lang, scope, progress = {}, done = {})
            }
        }
    }
}
