package dev.clemiz.workout.data

import java.math.BigDecimal

/** What the weight section suggests for an exercise, based on the last session that logged weights for it. */
data class Recommendation(
    /** Suggested working weight, e.g. "42.5". */
    val weight: String,
    /** Heaviest weight from last time, e.g. "40". */
    val lastTop: String,
    /** Weights per set from last time, exactly as typed. */
    val lastWeights: List<String>,
    /** True when "Reps reached" was tapped last time, so [weight] = [lastTop] + increment. */
    val increased: Boolean,
)

fun recommend(exercise: Exercise, last: ExerciseLog?): Recommendation? {
    if (last == null) return null
    val top = last.weights.mapNotNull { it.trim().toBigDecimalOrNull() }.maxOrNull() ?: return null
    val weight = if (last.repsReached) top + BigDecimal.valueOf(exercise.increment) else top
    return Recommendation(formatKg(weight), formatKg(top), last.weights, last.repsReached)
}

/** Adds [kg] to a typed weight; blank or unparsable input is returned unchanged. */
fun addKg(weight: String, kg: Double): String =
    weight.trim().toBigDecimalOrNull()?.let { formatKg(it + BigDecimal.valueOf(kg)) } ?: weight

/** 2.5 → "2.5", 40.0 → "40" */
fun formatKg(kg: BigDecimal): String = kg.stripTrailingZeros().toPlainString()

fun formatKg(kg: Double): String = formatKg(BigDecimal.valueOf(kg))
