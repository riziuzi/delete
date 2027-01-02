@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.pay
import android.content.Context
object Pro { const val YEAR = "y"; const val MONTH = "m"; const val REMIND = "remind"; const val REMIND_DAYS = 2; fun remind(c: Context) {}; fun sells(c: Context) = false; fun open(c: Context) = com.riziuzi.bamboo.web.Choices.flag(c, "pro"); fun forget(c: Context) {}; fun fresh() {}; fun refresh(c: Context) {}; fun buy(a: android.app.Activity, p: String) {}; fun manage(c: Context) {}; fun state(c: Context) = emptyMap<String, Any?>() }
