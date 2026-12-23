package org.pyfold.yoloclass

import java.time.LocalDate

/** Shares of a term in per cent. */
data class Weights(val plain: Int, val sor: Int, val soch: Int, val young: Boolean = false)

/**
 * The rules of the Ministry (order 125, edition of 16 September 2026):
 * classes 5 to 11: lessons 25 %, sections 25 %, term 50 %; classes 2 to 4: lessons 50 %, works 50 %.
 * What has not been written yet is left out and the rest is scaled, so it is the result "if the term ended today".
 */
object Grades {
    fun rules(parallel: Int) = when {
        Prefs.own -> Weights(Prefs.plain, Prefs.sor, Prefs.soch)
        parallel in 1..4 -> Weights(50, 50, 0, true)
        else -> Weights(25, 25, 50)
    }

    private fun part(k: Kind, w: Weights) = when (k) {
        Kind.Plain -> 0
        Kind.Sor, Kind.Mid -> 1
        Kind.Soch -> if (w.young) 1 else 2
    }

    fun share(marks: List<Mark>, w: Weights, part: Int): Double? {
        val list = marks.filter { part(it.kind, w) == part }
        val max = list.sumOf { it.max }
        return if (max > 0) (list.sumOf { it.value } / max * 100).coerceAtMost(100.0) else null
    }

    fun total(marks: List<Mark>, w: Weights): Double? {
        var sum = 0.0
        var all = 0
        for ((n, k) in listOf(w.plain, w.sor, w.soch).withIndex()) {
            val p = share(marks, w, n) ?: continue
            sum += p * k
            all += k
        }
        return if (all > 0) sum / all else null
    }

    /** Per cent are rounded before they become a grade, so 84.5 is already a five. */
    fun grade(p: Double) = when { p >= 84.5 -> 5; p >= 64.5 -> 4; p >= 39.5 -> 3; else -> 2 }
    fun floor(grade: Int) = when (grade) { 5 -> 84.5; 4 -> 64.5; else -> 39.5 }

    /** How many per cent are missing to the next grade, if it is near. */
    fun near(p: Double): Pair<Int, Double>? = grade(p).takeIf { it < 5 }?.let { g -> (floor(g + 1) - p).takeIf { it <= 5 }?.let { g + 1 to it } }

    fun made(kind: Kind, value: Double, max: Double) = Mark("", "", "", LocalDate.MAX, kind, value, max)

    /** The least number of points for one more work that gives the wanted grade, or null if even all of them don't. */
    fun need(marks: List<Mark>, w: Weights, kind: Kind, max: Int, grade: Int): Int? =
        (0..max).firstOrNull { (total(marks + made(kind, it.toDouble(), max.toDouble()), w) ?: 0.0) >= floor(grade) - 1e-9 }

    /** How many tens for lessons are missing; null when more than thirty would not do. */
    fun tens(marks: List<Mark>, w: Weights, grade: Int): Int? =
        (0..30).firstOrNull { n -> (total(marks + List(n) { made(Kind.Plain, 10.0, 10.0) }, w) ?: 0.0) >= floor(grade) - 1e-9 }
}
