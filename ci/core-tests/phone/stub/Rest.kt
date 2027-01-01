@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.rest

import android.content.Context
import android.content.Intent

class NextWidget { companion object {
    fun ids(c: Context): IntArray = if (fake.Phone.widget) intArrayOf(1) else IntArray(0)
    /** What the button was drawn with last: "Answer" stands there only while a check-in waits. */
    var answer = false
    fun refresh(c: Context) { answer = kotlinx.coroutines.runBlocking { com.riziuzi.bamboo.data.BambooDb.get(c).dao().active()?.awaitingVoiceReply == true } }
    fun offer(c: Context) = false
    fun canOffer(c: Context) = false } }
class OnActivity : android.app.Activity() { companion object { fun intent(c: Context) = Intent(c, OnActivity::class.java) } }
