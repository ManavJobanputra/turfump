package com.turfump.core.engine

import kotlin.math.abs
import kotlin.math.exp

/**
 * Confidence = margin factor × evidence quality. A call on the line is a coin flip (0.5 × quality);
 * a call well clear of it approaches the quality of the evidence.
 */
data class ConfidenceModel(
    val autoAcceptThreshold: Double = 0.85,
    val wideSigmaM: Double = 0.04,
    val heightSigmaM: Double = 0.05,
    val lineSigmaM: Double = 0.08,
    val stumpsSigmaM: Double = 0.03,
    val runOutSigmaMs: Double = 25.0,
) {
    fun score(margin: Double?, sigma: Double, quality: Double): Double {
        val m = if (margin == null) 0.5 else 0.5 + 0.5 * (1 - exp(-abs(margin) / sigma))
        return (m * quality.coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0)
    }

    fun accepts(confidence: Double) = confidence >= autoAcceptThreshold
}
