package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTransactionParserTest {

    private val zone = ZoneId.of("Europe/Berlin")

    @Test
    fun `Revolut EN CSV erkennt Ausgaben, Eingaenge, Gebuehren und filtert Status sowie Nicht-EUR`() {
        val csv = """
            Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance
            CARD_PAYMENT,Current,2026-08-05 14:12:00,2026-08-05 14:13:00,REWE Markt,-14.50,0.50,EUR,COMPLETED,1200.00
            TRANSFER,Current,2026-08-04 09:00:00,2026-08-04 09:05:00,Person A,250.00,1.00,EUR,COMPLETED,1215.00
            CARD_PAYMENT,Current,2026-08-03 10:00:00,,Abgelehnter Laden,-9.99,0.00,EUR,DECLINED,965.00
            CARD_PAYMENT,Current,2026-08-03 11:00:00,,Stornierter Laden,-19.99,0.00,EUR,REVERTED,965.00
            CARD_PAYMENT,Current,2026-08-03 12:00:00,,Offener Laden,-5.00,0.00,EUR,PENDING,965.00
            CARD_PAYMENT,Current,2026-08-02 15:00:00,2026-08-02 15:01:00,US Coffee,-4.50,0.00,USD,COMPLETED,965.00
        """.trimIndent()

        val rules = listOf(
            SpendingKern.MerchantRuleInput("rewe", SpendingKern.Categories.GROCERIES, TransactionDirection.EXPENSE, 1L),
        )
        val result = CsvTransactionParser.parseText(csv, merchantRules = rules, zoneId = zone)

        assertEquals(CsvBankFormat.REVOLUT, result.format)
        assertEquals(2, result.candidates.size)
        assertEquals(3, result.skippedStatusCount)
        assertEquals(1, result.skippedNonEurCount)

        val expense = result.candidates[0]
        assertEquals(TransactionDirection.EXPENSE, expense.direction)
        assertEquals(1_500L, expense.amountCents) // 14,50 + 0,50 Gebuehr
        assertEquals("REWE Markt", expense.merchant)
        assertEquals(LocalDate.of(2026, 8, 5), expense.day)
        assertEquals(SpendingKern.Categories.GROCERIES, expense.suggestedCategory)

        val income = result.candidates[1]
        assertEquals(TransactionDirection.INCOME, income.direction)
        assertEquals(24_900L, income.amountCents) // 250,00 - 1,00 Gebuehr
        assertEquals("Person A", income.merchant)
        assertEquals(SpendingKern.Categories.INCOME, income.suggestedCategory)
    }

    @Test
    fun `Revolut DE CSV verarbeitet deutsche Kommas und deutsche Statuswerte`() {
        val csv = """
            Art;Produkt;Startdatum;Abgeschlossen am;Beschreibung;Betrag;Gebühr;Währung;Status;Kontostand
            Kartenzahlung;Giro;2026-08-06 18:20:00;2026-08-06 18:22:00;"Bäckerei Müller";-8,40;0,00;EUR;ABGESCHLOSSEN;1.191,60
            Kartenzahlung;Giro;2026-08-06 19:00:00;;"Fehlversuch";-12,00;0,00;EUR;FEHLGESCHLAGEN;1.191,60
            Kartenzahlung;Giro;2026-08-06 19:30:00;;"Storno";-15,00;0,00;EUR;RÜCKGÄNGIG GEMACHT;1.191,60
        """.trimIndent()

        val result = CsvTransactionParser.parseText(csv, zoneId = zone)
        assertEquals(CsvBankFormat.REVOLUT, result.format)
        assertEquals(1, result.candidates.size)
        assertEquals(2, result.skippedStatusCount)
        assertEquals(840L, result.candidates.single().amountCents)
        assertEquals("Bäckerei Müller", result.candidates.single().merchant)
    }

    @Test
    fun `DKB Girokonto Klassik ISO-8859-1 ueberspringt Metadaten und liest Tausenderpunkte und Umlaute`() {
        val rawCsv = """
            "Kontonummer:";"DE00 1203 0000 0000 0000 00 / Girokonto";
            "Von:";"01.07.2026";
            "Bis:";"08.08.2026";
            "Kontostand vom 08.08.2026:";"1.200,25 EUR";

            "Buchungstag";"Wertstellung";"Buchungstext";"Auftraggeber / Begünstigter";"Verwendungszweck";"Kontonummer";"BLZ";"Betrag (EUR)";"Gläubiger-ID";"Mandatsreferenz";"Kundenreferenz";
            "01.08.2026";"01.08.2026";"Dauerauftrag";"Hausverwaltung Süd";"Miete August 2026";"DE111";"100";"-1.234,56";"";"";"";
            "03.08.2026";"03.08.2026";"Gutschrift";"Arbeitgeber GmbH";"Erstattung Fahrtkosten";"DE222";"200";"250,00";"";"";"";
        """.trimIndent()
        val isoBytes = rawCsv.toByteArray(Charset.forName("ISO-8859-1"))

        val result = CsvTransactionParser.parseBytes(isoBytes, zoneId = zone)
        assertEquals(CsvBankFormat.DKB_GIRO, result.format)
        assertEquals(2, result.candidates.size)

        val rent = result.candidates[0]
        assertEquals(TransactionDirection.EXPENSE, rent.direction)
        assertEquals(123_456L, rent.amountCents)
        assertEquals(LocalDate.of(2026, 8, 1), rent.day)
        assertEquals("Hausverwaltung Süd", rent.merchant)
        assertEquals("Miete August 2026", rent.note)

        val refund = result.candidates[1]
        assertEquals(TransactionDirection.INCOME, refund.direction)
        assertEquals(25_000L, refund.amountCents)
        assertEquals("Arbeitgeber GmbH", refund.merchant)
    }

    @Test
    fun `DKB Girokonto Neu mit UTF-8-BOM erkennt Empfaenger, Zahler, Unicode-Minus und filtert Vorgemerkt`() {
        val csvText = """
            "Konto";"Girokonto"
            "Kontostand";"1.500,00 €"

            "Buchungsdatum";"Wertstellung";"Status";"Zahlungspflichtige*r";"Zahlungsempfänger*in";"Verwendungszweck";"Umsatztyp";"IBAN";"Betrag (€)"
            "05.08.2026";"05.08.2026";"Gebucht";"Max Beispiel";"EDEKA Center";"Einkauf 05.08.";"Ausgang";"DE00";"−64,20 €"
            "06.08.2026";"06.08.2026";"Gebucht";"Person B";"Max Beispiel";"Auslage Konzert";"Eingang";"DE11";"+45,00 €"
            "08.08.2026";"08.08.2026";"Vorgemerkt";"Max Beispiel";"Tankstelle";"Vorgemerkte Zahlung";"Ausgang";"DE22";"-50,00 €"
        """.trimIndent()
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            csvText.toByteArray(StandardCharsets.UTF_8)

        val result = CsvTransactionParser.parseBytes(bomBytes, zoneId = zone)
        assertEquals(CsvBankFormat.DKB_GIRO, result.format)
        assertEquals(2, result.candidates.size)
        assertEquals(1, result.skippedStatusCount)

        assertEquals("EDEKA Center", result.candidates[0].merchant)
        assertEquals(6_420L, result.candidates[0].amountCents)
        assertEquals(TransactionDirection.EXPENSE, result.candidates[0].direction)

        assertEquals("Person B", result.candidates[1].merchant)
        assertEquals(4_500L, result.candidates[1].amountCents)
        assertEquals(TransactionDirection.INCOME, result.candidates[1].direction)
    }

    @Test
    fun `DKB Kreditkarte CSV parst abgerechnete Umsaetze und ignoriert offene`() {
        val csv = """
            "Kreditkarte:";"4999 ******** 1234";
            "Saldo:";"-120,50 EUR";

            "Umsatz abgerechnet";"Wertstellung";"Belegdatum";"Beschreibung";"Betrag (EUR)";"Ursprünglicher Betrag";
            "Ja";"04.08.2026";"02.08.2026";"Bahn Online Ticket";"-49,90";"";
            "Nein";"08.08.2026";"08.08.2026";"Hotel Kaution";"-150,00";"";
        """.trimIndent()

        val result = CsvTransactionParser.parseText(csv, zoneId = zone)
        assertEquals(CsvBankFormat.DKB_CARD, result.format)
        assertEquals(1, result.candidates.size)
        assertEquals(1, result.skippedStatusCount)
        assertEquals(LocalDate.of(2026, 8, 2), result.candidates.single().day)
        assertEquals(4_990L, result.candidates.single().amountCents)
        assertEquals("Bahn Online Ticket", result.candidates.single().merchant)
    }

    @Test
    fun `Exakte CSV-Dubletten und weiche Dubletten gegen Revolut-Push werden zuverlaessig erkannt`() {
        val csv = """
            Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance
            CARD_PAYMENT,Current,2026-08-05 14:10:00,2026-08-06 08:00:00,REWE Sagt Danke 421,-14.50,0.00,EUR,COMPLETED,1000.00
            CARD_PAYMENT,Current,2026-08-04 09:00:00,2026-08-04 09:05:00,Café Ecke,-3.50,0.00,EUR,COMPLETED,1014.50
            CARD_PAYMENT,Current,2026-08-04 15:00:00,2026-08-04 15:05:00,Café Ecke,-3.50,0.00,EUR,COMPLETED,1011.00
            CARD_PAYMENT,Current,2026-08-07 11:00:00,2026-08-07 11:05:00,Apotheke Nord,-18.90,0.00,EUR,COMPLETED,992.10
        """.trimIndent()

        // Vorhandene Buchungen: 1 Revolut-Push vom Vortag (05.08., REWE Markt, 14,50 €) + 1 exakter CSV-Hash
        val firstPass = CsvTransactionParser.parseText(csv, zoneId = zone)
        assertEquals(4, firstPass.candidates.size)
        // Zwei reale Kaffees am selben Tag bekommen unterschiedliche Hashes
        assertTrue(firstPass.candidates[1].dedupeHash != firstPass.candidates[2].dedupeHash)

        val existing = listOf(
            SpendingKern.TransactionInput(
                id = "push-1",
                amountCents = 1_450L,
                direction = TransactionDirection.EXPENSE,
                merchant = "REWE Markt",
                category = SpendingKern.Categories.GROCERIES,
                day = LocalDate.of(2026, 8, 5), // 1 Tag Differenz zum CSV-Completed-Date 06.08.
                timestampMillis = 1_785_931_800_000L,
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "revolut-push-hash-1",
            ),
            SpendingKern.TransactionInput(
                id = "csv-existing",
                amountCents = 1_890L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Apotheke Nord",
                category = SpendingKern.Categories.HEALTH,
                day = LocalDate.of(2026, 8, 7),
                timestampMillis = 1_786_100_000_000L,
                source = TransactionSource.CSV,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = firstPass.candidates[3].dedupeHash,
            ),
        )

        val secondPass = CsvTransactionParser.parseText(csv, existingTransactions = existing, zoneId = zone)
        assertEquals(CsvDuplicateReason.SOFT_MATCH, secondPass.candidates[0].duplicateReason)
        assertNull(secondPass.candidates[1].duplicateReason)
        assertNull(secondPass.candidates[2].duplicateReason)
        assertEquals(CsvDuplicateReason.EXACT_HASH, secondPass.candidates[3].duplicateReason)
        assertEquals(2, secondPass.newCount)
        assertEquals(2, secondPass.duplicateCount)
    }

    @Test
    fun `Unbekanntes Format liefert UNKNOWN ohne Absturz`() {
        val garbage = "SpalteA;SpalteB;SpalteC\n1;2;3"
        val result = CsvTransactionParser.parseText(garbage, zoneId = zone)
        assertEquals(CsvBankFormat.UNKNOWN, result.format)
        assertFalse(result.recognized)
        assertTrue(result.candidates.isEmpty())
    }
}
