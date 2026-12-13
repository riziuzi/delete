package com.riziuzi.utho.ui

import androidx.compose.ui.draw.clip

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.clickable

import androidx.compose.foundation.background

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * "Why Utho needs this", shown before Android's own permission question (Google Play asks for this:
 * say what is used and why, then the person agrees with a tap; tapping away is not a yes).
 */
@Composable
fun DisclosureDialog(
    title: String,
    lines: List<Pair<ImageVector, String>>,
    agree: String,
    tag: String,
    onAgree: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = LocalUtho.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(c.surf)
                .padding(24.dp).testTag(tag),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = c.ink)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                lines.forEach { (icon, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        UIconTile(icon)
                        Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = c.body)
                    }
                }
            }
            BigButton(agree, onAgree, Modifier.testTag("$tag-agree"), pill = true, height = 52.dp)
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).clickable(onClick = onCancel).testTag("$tag-cancel"),
                contentAlignment = Alignment.Center,
            ) { Text(tr("Not now", "Abhi nahi"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.muted) }
        }
    }
}

/** Before the desk check is first turned on. */
@Composable
fun DeskConsentDialog(onAgree: () -> Unit, onCancel: () -> Unit) = DisclosureDialog(
    title = tr("Turn on desk check?", "Desk check on karein?"),
    lines = listOf(
        UIcons.camera to tr(
            "While you study with the phone on a stand, Utho uses the front camera 3 to 4 times an hour, even with the screen off and the phone locked.",
            "Jab aap phone stand par rakhkar padhte hain, Utho ghante mein 3 se 4 baar front camera use karta hai, screen off aur phone lock hone par bhi.",
        ),
        UIcons.bell to tr("A notice shows 5 seconds before each photo.", "Har photo se 5 second pehle notice aata hai."),
        UIcons.close to tr(
            "Each photo is checked on this phone for a person at the desk, then thrown away at once. Photos are never saved or sent anywhere. Only “at the desk: yes or no” is kept.",
            "Har photo isi phone par check hoti hai ki desk par koi hai ya nahi, phir turant hata di jaati hai. Photo kabhi save ya kahin bheji nahi jaati. Sirf “desk par: haan ya nahi” rakha jaata hai.",
        ),
        UIcons.stop to tr(
            "It only runs while you're studying. Stop it any time from the timer notification or You > Auto tracking.",
            "Yeh sirf padhai ke waqt chalta hai. Timer notification ya You > Auto tracking se kabhi bhi band karein.",
        ),
    ),
    agree = tr("Turn on desk check", "Desk check on karein"),
    tag = "deskConsent",
    onAgree = onAgree,
    onCancel = onCancel,
)

/** Before opening the Usage access setting. */
@Composable
fun UsageConsentDialog(onAgree: () -> Unit, onCancel: () -> Unit) = DisclosureDialog(
    title = tr("Let Utho see app use?", "Utho app use dekh sake?"),
    lines = listOf(
        UIcons.lock to tr(
            "Utho reads which app was open, and for how long, during your study time only. Time in other apps (Instagram, YouTube…) isn't counted as study.",
            "Utho sirf padhai ke time mein dekhta hai kaunsa app kitni der khula tha. Doosre apps (Instagram, YouTube…) ka time padhai mein count nahi hota.",
        ),
        UIcons.lock to tr(
            "Only the app's name and the minutes are kept, on this phone. Nothing is sent anywhere.",
            "Sirf app ka naam aur minute isi phone par rakhe jaate hain. Kuch bhi kahin nahi bheja jaata.",
        ),
        UIcons.stop to tr(
            "Next, Android's Usage access page opens: find Utho and turn it on. You can turn it off there any time.",
            "Ab Android ka Usage access page khulega: Utho dhoondhkar on karein. Wahin kabhi bhi off kar sakte hain.",
        ),
    ),
    agree = tr("Continue", "Aage"),
    tag = "usageConsent",
    onAgree = onAgree,
    onCancel = onCancel,
)

/** Before asking for the microphone (voice check-ins). */
@Composable
fun MicConsentDialog(listenSec: Int, onAgree: () -> Unit, onCancel: () -> Unit) = DisclosureDialog(
    title = tr("Use the microphone for check-ins?", "Check-in ke liye mic use karein?"),
    lines = listOf(
        UIcons.mic to tr(
            "While you study, Utho asks “Kya padha?” at random times and listens for up to $listenSec seconds for your answer.",
            "Padhai ke beech Utho kabhi bhi “Kya padha?” poochta hai aur aapke jawaab ke liye $listenSec second tak sunta hai.",
        ),
        UIcons.lock to tr(
            "Your answer is turned into text by the phone's speech service, on the phone when it can. Utho keeps only the text; sound is never saved.",
            "Aapka jawaab phone ki speech service text mein badalti hai, ho sake to phone par hi. Utho sirf text rakhta hai; awaaz kabhi save nahi hoti.",
        ),
    ),
    agree = tr("Allow microphone", "Mic allow karein"),
    tag = "micConsent",
    onAgree = onAgree,
    onCancel = onCancel,
)

/** The privacy policy, the same text as PRIVACY.md (the public link given to Google Play). */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    ScreenScaffold(title = tr("Privacy policy", "Privacy policy"), onBack = onBack) {
        Muted("Effective ${PrivacyText.EFFECTIVE}")
        PrivacyText.sections.forEach { (title, paras) ->
            CardBox {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                paras.forEach { Text(it, fontSize = 15.sp, lineHeight = 21.sp) }
            }
        }
        Muted(PrivacyText.URL)
    }
}
