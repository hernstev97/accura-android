package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.TransactionDirection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RevolutNotificationParserTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val postTime = Instant.parse("2026-08-08T10:00:30Z").toEpochMilli()
    private val expectedDay = LocalDate.of(2026, 8, 8)

    @Test
    fun `deutsche Kartenzahlungen und Abbuchungen werden exakt erkannt`() {
        val a = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 14,50 € bei REWE bezahlt",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(a)
        assertEquals(1_450L, a!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, a.direction)
        assertEquals("REWE", a.merchant)
        assertEquals(expectedDay, a.day)

        val b = RevolutNotificationParser.parse(
            title = null,
            text = "14,50 € bezahlt bei REWE",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_450L, b!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, b.direction)
        assertEquals("REWE", b.merchant)

        val c = RevolutNotificationParser.parse(
            title = null,
            text = "−14,50 € · REWE",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_450L, c!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, c.direction)
        assertEquals("REWE", c.merchant)

        val d = RevolutNotificationParser.parse(
            title = "Überweisung",
            text = "Du hast 1.234,56 € an Vermieter überwiesen",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(123_456L, d!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, d.direction)
        assertEquals("Vermieter", d.merchant)
    }

    @Test
    fun `englische Kartenzahlungen werden exakt erkannt`() {
        val a = RevolutNotificationParser.parse(
            title = "Card payment",
            text = "Paid €14.50 at REWE",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_450L, a!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, a.direction)
        assertEquals("REWE", a.merchant)

        val b = RevolutNotificationParser.parse(
            title = null,
            text = "Card payment of €14.50 at REWE",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_450L, b!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, b.direction)
        assertEquals("REWE", b.merchant)

        val c = RevolutNotificationParser.parse(
            title = null,
            text = "-€1,234.56 · Pret A Manger",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(123_456L, c!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, c.direction)
        assertEquals("Pret A Manger", c.merchant)
    }

    @Test
    fun `Eingaenge Ueberweisungen und Rueckerstattungen DE und EN werden erkannt`() {
        val a = RevolutNotificationParser.parse(
            title = "Geldeingang",
            text = "Du hast 250,00 € von Max erhalten",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(25_000L, a!!.amountCents)
        assertEquals(TransactionDirection.INCOME, a.direction)
        assertEquals("Max", a.merchant)

        val b = RevolutNotificationParser.parse(
            title = null,
            text = "Received €250.00 from Max Mustermann",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(25_000L, b!!.amountCents)
        assertEquals(TransactionDirection.INCOME, b.direction)
        assertEquals("Max Mustermann", b.merchant)

        val c = RevolutNotificationParser.parse(
            title = null,
            text = "+45,00 €",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(4_500L, c!!.amountCents)
        assertEquals(TransactionDirection.INCOME, c.direction)
        assertEquals("Revolut Eingang", c.merchant)

        val d = RevolutNotificationParser.parse(
            title = null,
            text = "Rückerstattung 12,99 € von Amazon",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_299L, d!!.amountCents)
        assertEquals(TransactionDirection.INCOME, d.direction)
        assertEquals("Amazon", d.merchant)

        val e = RevolutNotificationParser.parse(
            title = null,
            text = "Refund of €12.99 from Amazon",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertEquals(1_299L, e!!.amountCents)
        assertEquals(TransactionDirection.INCOME, e.direction)
        assertEquals("Amazon", e.merchant)

        val dashRefund = RevolutNotificationParser.parse(
            title = null,
            text = "Rückerstattung - 12,99 € von Amazon",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(dashRefund)
        assertEquals(1_299L, dashRefund!!.amountCents)
        assertEquals(TransactionDirection.INCOME, dashRefund.direction)
        assertEquals("Amazon", dashRefund.merchant)

        val dashIncome = RevolutNotificationParser.parse(
            title = null,
            text = "Geldeingang - 50,00 €",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(dashIncome)
        assertEquals(5_000L, dashIncome!!.amountCents)
        assertEquals(TransactionDirection.INCOME, dashIncome.direction)

        val eurSignedExpense = RevolutNotificationParser.parse(
            title = null,
            text = "EUR -14.50 · REWE",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(eurSignedExpense)
        assertEquals(1_450L, eurSignedExpense!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, eurSignedExpense.direction)
        assertEquals("REWE", eurSignedExpense.merchant)
    }

    @Test
    fun `Haendlernamen mit otp-Teilstring werden nicht faelschlich herausgefiltert`() {
        val hotpot = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 16,50 € bei Hotpot Palace bezahlt",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(hotpot)
        assertEquals(1_650L, hotpot!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, hotpot.direction)
        assertEquals("Hotpot Palace", hotpot.merchant)

        val spotpay = RevolutNotificationParser.parse(
            title = "Card payment",
            text = "Paid €8.00 at Spotpay",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(spotpay)
        assertEquals(800L, spotpay!!.amountCents)
        assertEquals("Spotpay", spotpay.merchant)
    }

    @Test
    fun `Fremdwaehrung nutzt enthaltenen EUR-Betrag und ignoriert reine Fremdwaehrung`() {
        val deFx = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 10,00 GBP (11,85 €) bei Pret bezahlt",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(deFx)
        assertEquals(1_185L, deFx!!.amountCents)
        assertEquals(TransactionDirection.EXPENSE, deFx.direction)
        assertEquals("Pret", deFx.merchant)

        val enFx = RevolutNotificationParser.parse(
            title = "Card payment",
            text = "Paid £10.00 (€11.85) at Pret",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNotNull(enFx)
        assertEquals(1_185L, enFx!!.amountCents)
        assertEquals("Pret", enFx.merchant)

        val onlyUsd = RevolutNotificationParser.parse(
            title = "Card payment",
            text = "Paid $20.00 at Coffee Shop",
            postTimeMillis = postTime,
            zoneId = zone,
        )
        assertNull(onlyUsd)
    }

    @Test
    fun `OTP Sicherheits Werbe und abgelehnte Meldungen werden ignoriert`() {
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Dein Bestätigungscode ist 123456. Gib ihn nicht weiter.",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "123456 is your Revolut verification code",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Authorize payment",
                text = "Confirm your €14.50 payment at REWE in the app",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Abgelehnt",
                text = "Zahlung über 14,50 € bei REWE abgelehnt",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Freunde einladen und 50 € Bonus erhalten",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Kursalarm",
                text = "EUR/USD hat deinen Zielkurs erreicht",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "14,50 € bei REWE storniert",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Reversed €14.50 at REWE",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Cancelled payment of €14.50 at REWE",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Canceled €14.50 at REWE",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "3DS",
                text = "Approve €14.50 payment at REWE",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Freigabe",
                text = "Bestätige die Zahlung über 14,50 € bei REWE",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
        assertNull(
            RevolutNotificationParser.parse(
                title = "Revolut",
                text = "Dein OTP ist 123456 für 14,50 €",
                postTimeMillis = postTime,
                zoneId = zone,
            ),
        )
    }

    @Test
    fun `dedupeHash ist deterministisch im 2-Minuten-Fenster und unterscheidet Betrag oder spaetere Buchung`() {
        val first = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 14,50 € bei REWE bezahlt",
            postTimeMillis = 1_786_183_210_000L, // bucket 14884860
            zoneId = zone,
        )!!
        val repeatedSlightlyLater = RevolutNotificationParser.parse(
            title = null,
            text = "−14,50 € · rewe ",
            postTimeMillis = 1_786_183_290_000L, // gleicher 2-Minuten-Bucket (14884860)
            zoneId = zone,
        )!!
        assertEquals(first.dedupeHash, repeatedSlightlyLater.dedupeHash)

        val differentAmount = RevolutNotificationParser.parse(
            title = null,
            text = "−14,51 € · REWE",
            postTimeMillis = 1_786_183_210_000L,
            zoneId = zone,
        )!!
        assertNotEquals(first.dedupeHash, differentAmount.dedupeHash)

        val laterWindow = RevolutNotificationParser.parse(
            title = null,
            text = "−14,50 € · REWE",
            postTimeMillis = 1_786_183_400_000L, // späterer 2-Minuten-Bucket
            zoneId = zone,
        )!!
        assertNotEquals(first.dedupeHash, laterWindow.dedupeHash)
    }
}
