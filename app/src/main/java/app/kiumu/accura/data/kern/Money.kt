package app.kiumu.accura.data.kern

import java.math.BigInteger
import kotlin.math.abs

/**
 * Exakte Ganzzahl-Arithmetik in Cent (`Long`), ohne `Float` oder `Double`.
 * Multiplikation mit anschließender Division läuft über [BigInteger], damit
 * Zwischenwerte nicht überlaufen.
 */
object Money {

    fun addCents(left: Long, right: Long): Long = Math.addExact(left, right)

    fun sumCents(values: Iterable<Long>): Long {
        var total = 0L
        for (v in values) total = addCents(total, v)
        return total
    }

    /** `floor(a * b / c)` für `c > 0`, exakt. */
    fun floorMulDiv(a: Long, b: Long, c: Long): Long {
        require(c > 0L) { "Teiler muss positiv sein." }
        val numerator = BigInteger.valueOf(a).multiply(BigInteger.valueOf(b))
        val divisor = BigInteger.valueOf(c)
        val (quotient, remainder) = numerator.divideAndRemainder(divisor)
        val adjusted = if (remainder.signum() != 0 && numerator.signum() < 0) {
            quotient.subtract(BigInteger.ONE)
        } else {
            quotient
        }
        return adjusted.longValueExact()
    }

    /**
     * `round(a * b / c)` für `c > 0`, exakt. Halbe Werte runden von null weg
     * (`2,5 -> 3`, `-2,5 -> -3`). Einzige Rundungsregel für Cent und Basispunkte.
     */
    fun mulDivRound(a: Long, b: Long, c: Long): Long {
        require(c > 0L) { "Teiler muss positiv sein." }
        val numerator = BigInteger.valueOf(a).multiply(BigInteger.valueOf(b))
        val divisor = BigInteger.valueOf(c)
        val negative = numerator.signum() < 0
        val magnitude = if (negative) numerator.negate() else numerator
        val (quotient, remainder) = magnitude.divideAndRemainder(divisor)
        val rounded = if (remainder.shiftLeft(1) >= divisor) {
            quotient.add(BigInteger.ONE)
        } else {
            quotient
        }
        return (if (negative) rounded.negate() else rounded).longValueExact()
    }

    fun floorDiv(a: Long, c: Long): Long = floorMulDiv(a, 1L, c)

    /** Anteil in Basispunkten (10.000 = 100 %); `null` ohne positive Bezugsgröße. */
    fun ratioBps(part: Long, whole: Long): Int? =
        if (whole > 0L) mulDivRound(part, 10_000L, whole).toInt() else null

    /**
     * Anteile am Ganzen in Basispunkten, die sich exakt auf 10.000 summieren.
     * Rest nach dem Runden geht an den größten Anteil (bei Gleichstand an den ersten).
     */
    fun splitBps(parts: List<Long>, whole: Long): List<Int?> {
        if (whole <= 0L) return parts.map { null }
        if (parts.isEmpty()) return emptyList()
        val shares = parts.map { mulDivRound(it, 10_000L, whole).toInt() }.toMutableList()
        val rest = 10_000 - shares.sum()
        var largest = 0
        for (i in 1 until parts.size) {
            if (parts[i] > parts[largest]) largest = i
        }
        shares[largest] = shares[largest] + rest
        return shares
    }

    /**
     * Ganze Prozent je Anteil, summiert auf genau 100 (Verfahren des größten Rests).
     * Bei negativem Anteil oder wenn die Summe von [whole] abweicht: einzeln runden,
     * Rest an den größten Anteil.
     */
    fun splitWholePercent(parts: List<Long>, whole: Long): List<Int?> {
        if (whole <= 0L) return parts.map { null }
        if (parts.isEmpty()) return emptyList()
        val exact = parts.all { it >= 0L } && sumCents(parts) == whole
        if (!exact) {
            val shares = parts.map { mulDivRound(it, 100L, whole).toInt() }.toMutableList()
            var largest = 0
            for (i in 1 until parts.size) {
                if (parts[i] > parts[largest]) largest = i
            }
            shares[largest] = shares[largest] + 100 - shares.sum()
            return shares
        }
        val shares = parts.map { floorMulDiv(it, 100L, whole).toInt() }.toMutableList()
        val bigWhole = BigInteger.valueOf(whole)
        val remainders = parts.mapIndexed { index, part ->
            BigInteger.valueOf(part).multiply(BigInteger.valueOf(100L))
                .subtract(BigInteger.valueOf(shares[index].toLong()).multiply(bigWhole))
        }
        val order = parts.indices.sortedWith { a, b ->
            val cmp = remainders[b].compareTo(remainders[a])
            if (cmp != 0) cmp else a.compareTo(b)
        }
        val missing = 100 - shares.sum()
        for (k in 0 until missing) {
            val idx = order[k]
            shares[idx] = shares[idx] + 1
        }
        return shares
    }

    /** Monatszins in Cent: `Restschuld * Sollzins / 12`, kaufmännisch gerundet. */
    fun monthlyInterestCents(balanceCents: Long, nominalRateBps: Int): Long =
        mulDivRound(balanceCents, nominalRateBps.toLong(), 120_000L)

    fun safeAbs(value: Long): Long = abs(value)
}
