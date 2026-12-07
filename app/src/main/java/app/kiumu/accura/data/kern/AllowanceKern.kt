package app.kiumu.accura.data.kern

/**
 * Reines Ergebnis der Wochen- und Tagesrahmen-Berechnung bis zum nächsten Gehalt (ACC-23).
 * Alle Beträge in ganzzahligen `Long`-Cent.
 */
data class AllowanceBreakdown(
    val availableUntilSalaryCents: Long,
    val daysUntilSalary: Int,
    /** Abgerundeter Tagesrahmen in Cent; bei negativem Verfügbaren 0 (kein Spielraum). */
    val dailyCents: Long,
    /** Abgerundeter Wochenrahmen (7 Tage) bzw. Rest bis Gehalt bei < 7 Tagen; bei Minus 0. */
    val weeklyCents: Long,
    /** `true`, wenn bis zum Gehalt weniger als 7 Tage bleiben (Wochenrahmen = Restbetrag). */
    val isPartialWeek: Boolean,
    /** `true`, wenn [availableUntilSalaryCents] < 0 (Unterdeckung). */
    val isNegative: Boolean,
    /** Positive Unterdeckung in Cent bei negativem Verfügbaren, sonst 0. */
    val deficitCents: Long,
)

/**
 * Reine Berechnung von Wochen- und Tagesrahmen bis zum nächsten Gehaltstag.
 * Keine Division durch 0; keine Kommazahlen; immer abgerundet in `Long`-Cent.
 */
object AllowanceKern {

    fun calculate(
        availableUntilSalaryCents: Long,
        daysUntilSalary: Int,
    ): AllowanceBreakdown? {
        if (daysUntilSalary <= 0) return null
        if (availableUntilSalaryCents < 0L) {
            return AllowanceBreakdown(
                availableUntilSalaryCents = availableUntilSalaryCents,
                daysUntilSalary = daysUntilSalary,
                dailyCents = 0L,
                weeklyCents = 0L,
                isPartialWeek = daysUntilSalary < 7,
                isNegative = true,
                deficitCents = -availableUntilSalaryCents,
            )
        }
        val dailyCents = Money.floorDiv(availableUntilSalaryCents, daysUntilSalary.toLong())
        val isPartialWeek = daysUntilSalary < 7
        val weeklyCents = if (isPartialWeek) {
            availableUntilSalaryCents
        } else {
            Money.floorMulDiv(availableUntilSalaryCents, 7L, daysUntilSalary.toLong())
        }
        return AllowanceBreakdown(
            availableUntilSalaryCents = availableUntilSalaryCents,
            daysUntilSalary = daysUntilSalary,
            dailyCents = dailyCents,
            weeklyCents = weeklyCents,
            isPartialWeek = isPartialWeek,
            isNegative = false,
            deficitCents = 0L,
        )
    }
}
