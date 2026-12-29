package com.jarvis.assistant.audio

import kotlin.math.abs

/**
 * Lightweight on-device speaker signature for Boss Voice recognition.
 * Estimates fundamental pitch (via autocorrelation) and zero-crossing rate (ZCR).
 */
object BossVoiceVerifier {
    data class VoiceSignature(val pitchHz: Float, val zcr: Float)

    fun extractSignature(pcm16: ShortArray, sampleRate: Int = 16000): VoiceSignature? {
        if (pcm16.size < 640) return null
        var energy = 0.0
        var zeroCrossings = 0
        for (i in 1 until pcm16.size) {
            val s = pcm16[i].toDouble()
            energy += s * s
            if ((pcm16[i - 1] >= 0 && pcm16[i] < 0) || (pcm16[i - 1] < 0 && pcm16[i] >= 0)) {
                zeroCrossings++
            }
        }
        val rms = kotlin.math.sqrt(energy / pcm16.size)
        if (rms < 350.0) return null // too quiet

        val zcr = zeroCrossings.toFloat() / pcm16.size

        // Autocorrelation pitch estimation in human voice range (75 Hz .. 320 Hz)
        val minLag = sampleRate / 320
        val maxLag = (sampleRate / 75).coerceAtMost(pcm16.size / 2)
        var bestLag = minLag
        var bestCorr = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (i in 0 until (pcm16.size - lag)) {
                corr += pcm16[i].toDouble() * pcm16[i + lag].toDouble()
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        val pitchHz = if (bestLag > 0) sampleRate.toFloat() / bestLag else 140f
        return VoiceSignature(pitchHz = pitchHz, zcr = zcr)
    }

    fun isBossMatch(
        sample: VoiceSignature,
        enrolledPitchHz: Float,
        enrolledZcr: Float
    ): Boolean {
        if (enrolledPitchHz <= 0f) return true
        val pitchDiffRatio = abs(sample.pitchHz - enrolledPitchHz) / enrolledPitchHz
        val zcrDiff = abs(sample.zcr - enrolledZcr)
        return pitchDiffRatio <= 0.35f && zcrDiff <= 0.12f
    }
}
