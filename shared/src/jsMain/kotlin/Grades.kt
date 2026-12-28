@file:OptIn(ExperimentalJsExport::class)

import com.elg.studly.domain.model.GradeAccumulator
import com.elg.studly.domain.model.combineCcExam

@JsExport
fun courseAverage(continuous: Double?, exam: Double?): Double? = combineCcExam(continuous, exam)

@JsExport
class GradeCalculator {
    private val accumulator = GradeAccumulator()

    fun add(value: Double?, scale: Double?, coefficient: Double?) = accumulator.add(value, scale, coefficient)

    fun average(): Double? = accumulator.summary().weightedAverage
}
