package com.riziuzi.bamboo.pay

import com.riziuzi.bamboo.pay.Pro.Offer
import com.riziuzi.bamboo.pay.Pro.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the payment page shows is what Google charges: the right offer, the right price, the right days. */
class ProTest {
    private val year = Phase("₹299.00", 299_000_000L, "INR", "P1Y")
    private val month = Phase("₹99.00", 99_000_000L, "INR", "P1M")
    private val week = Phase("Free", 0L, "INR", "P7D")

    @Test fun theTrialIsOfferedWhileGoogleAllowsIt() {
        val p = Pro.best(listOf(Offer("yearly", null, "plain", listOf(year)), Offer("yearly", "trial", "free", listOf(week, year)), Offer("monthly", null, "m", listOf(month))))
        assertEquals(Pro.Plan("₹299", 299_000_000L, "INR", 7, "free"), p["yearly"])
        assertEquals(Pro.Plan("₹99", 99_000_000L, "INR", 0, "m"), p["monthly"])
    }

    @Test fun afterTheTrialOnlyThePriceIsLeft() = assertEquals(0, Pro.best(listOf(Offer("yearly", null, "plain", listOf(year))))["yearly"]!!.trialDays)

    @Test fun nothingToSell() = assertEquals(emptyMap<String, Pro.Plan>(), Pro.best(emptyList()))

    @Test fun theTrialInDays() = assertEquals(listOf(7, 14, 30, 0), listOf("P7D", "P2W", "P1M", "?").map(Pro::days))

    @Test fun pricesAreShort() = assertEquals(listOf("₹299", "₹1,299", "$2.49", "299 kr", "2,99 €"), listOf("₹299.00", "₹1,299.00", "$2.49", "299,00 kr", "2,99 €").map(Pro::tidy))

    @Test fun oneMonthOfTheYear() {
        assertEquals("₹25", Pro.perMonth(Pro.Plan("₹299", 299_000_000L, "INR", 0, "")))
        assertEquals("$0.42", Pro.perMonth(Pro.Plan("$4.99", 4_990_000L, "USD", 0, "")))
        assertEquals("25 kr", Pro.perMonth(Pro.Plan("299 kr", 299_000_000L, "SEK", 0, "")))
    }

    // A made-up code for this test. The real one and its hash stay outside the repository.
    private val secret = "salt:" + java.security.MessageDigest.getInstance("SHA-256").digest("saltTESTCODE23".toByteArray()).joinToString("") { "%02x".format(it) }

    @Test fun theCodeHoweverItIsTyped() = listOf("TEST-CODE-23", "test-code-23", " test code 23 ", "TESTCODE23", "test\u2013code\u201323").forEach { assertTrue(it, Pro.fits(it, secret)) }

    @Test fun anyOtherCodeIsRefused() = listOf("", " ", "-", "TEST-CODE-2", "TEST-CODE-234", "TEST-CODE-32", secret, secret.substringAfter(":")).forEach { assertFalse(it, Pro.fits(it, secret)) }

    @Test fun anAppWithoutACodeAcceptsNothing() = listOf("", ":", "salt:", ":" + "0".repeat(64), "salt:abc").forEach { s -> listOf("", "TEST-CODE-23", s).forEach { assertFalse(Pro.fits(it, s)) } }

    @Test fun theFirstPaymentFollowsTheTrial() = assertEquals(1_000L + 7 * 86_400_000L, Pro.firstPayment(1_000L, 7))
}
