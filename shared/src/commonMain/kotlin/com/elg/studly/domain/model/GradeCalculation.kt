package com.elg.studly.domain.model

data class GradeSummary(
    val weightedAverage: Double?,
    val gpa: Double?,
    val gradedCount: Int,
    val missingCoefficientCount: Int,
    val incomplete: Boolean
)

const val NOT_COUNTED_COEFFICIENT = -1.0

fun combineCcExam(ccAverage: Double?, examValue: Double?): Double? = when {
    ccAverage != null && examValue != null -> 0.5 * ccAverage + 0.5 * examValue
    ccAverage != null -> ccAverage
    examValue != null -> examValue
    else -> null
}

class GradeAccumulator {
    private var total = 0.0
    private var weights = 0.0
    private var graded = 0
    private var missingWeights = 0
    private var incomplete = false

    fun add(value: Double?, scale: Double?, coefficient: Double?) {
        if (coefficient == NOT_COUNTED_COEFFICIENT) return
        if (value == null || scale == null || !(scale > 0.0)) {
            incomplete = true
            return
        }
        val weight = coefficient?.takeIf { it > 0.0 } ?: run {
            missingWeights++
            1.0
        }
        total += value / scale * 20.0 * weight
        weights += weight
        graded++
    }

    fun summary(): GradeSummary {
        val average = if (weights > 0.0) total / weights else null
        return GradeSummary(
            weightedAverage = average,
            gpa = average?.let { (it / 20.0 * 4.0).coerceIn(0.0, 4.0) },
            gradedCount = graded,
            missingCoefficientCount = missingWeights,
            incomplete = incomplete || missingWeights > 0
        )
    }
}
