package com.example.speakerlowcut

import android.content.Context
import android.media.audiofx.Equalizer
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

object SpeakerEqManager {
    private const val TAG = "SpeakerEqManager"
    private const val PREFS_NAME = "speaker_low_cut_prefs"
    private const val KEY_ENABLED = "low_cut_enabled"
    private const val KEY_CUT_PERCENT = "low_cut_percent" // 0..100 how strongly lowest bands are cut

    private val equalizers = ConcurrentHashMap<Int, Equalizer>()

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
        applyToAllSessions()
    }

    fun getCutPercent(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CUT_PERCENT, 75)

    fun setCutPercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_CUT_PERCENT, clamped).apply()
        applyToAllSessions()
    }

    fun attachSession(context: Context, sessionId: Int) {
        if (sessionId == 0 && equalizers.containsKey(0)) {
            applySingle(context, 0)
            return
        }
        releaseSession(sessionId)
        try {
            val eq = Equalizer(100, sessionId)
            equalizers[sessionId] = eq
            applySingle(context, sessionId)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach Equalizer to session $sessionId: ${e.message}")
        }
    }

    fun releaseSession(sessionId: Int) {
        equalizers.remove(sessionId)?.let { eq ->
            try {
                eq.enabled = false
                eq.release()
            } catch (_: Exception) {
            }
        }
    }

    fun applyToAllSessions(contextHolder: Context? = null) {
        val keys = equalizers.keys.toList()
        for (id in keys) {
            val eq = equalizers[id] ?: continue
            try {
                // If called without context, toggle enabled state cleanly
                eq.enabled = eq.enabled
            } catch (_: Exception) {
            }
        }
    }

    fun applySettings(context: Context) {
        val enabled = isEnabled(context)
        val cutFraction = getCutPercent(context) / 100f

        if (!equalizers.containsKey(0)) {
            attachSession(context, 0)
        }

        for ((sessionId, eq) in equalizers) {
            try {
                if (!enabled) {
                    eq.enabled = false
                    continue
                }
                val numBands = eq.numberOfBands.toInt()
                if (numBands <= 0) continue

                val range = eq.bandLevelRange // [minMillibels, maxMillibels]
                val minLevel = range[0].toInt()

                // Cut bottom bands most strongly (band 0 = lowest frequency, e.g. ~60 Hz)
                for (band in 0 until numBands) {
                    val bandShort = band.toShort()
                    val weight = when (band) {
                        0 -> 1.0f
                        1 -> if (numBands > 2) 0.55f else 0.25f
                        else -> 0f
                    }
                    val targetLevel = (minLevel * cutFraction * weight)
                        .roundToInt()
                        .coerceIn(minLevel, range[1].toInt())
                    eq.setBandLevel(bandShort, targetLevel.toShort())
                }
                eq.enabled = true
            } catch (e: Exception) {
                Log.w(TAG, "Failed updating session $sessionId: ${e.message}")
            }
        }
    }

    private fun applySingle(context: Context, sessionId: Int) {
        applySettings(context)
    }

    fun getBandSummary(context: Context): String {
        val eq = equalizers[0] ?: try {
            Equalizer(0, 0).also { equalizers[0] = it }
        } catch (_: Exception) {
            null
        } ?: return "Session 0 EQ unavailable on this device"

        return try {
            val bands = eq.numberOfBands.toInt()
            val items = (0 until bands).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                val db = eq.getBandLevel(idx.toShort()) / 100f
                "${hz}Hz: ${"%.1f".format(db)}dB"
            }
            items.joinToString("  |  ")
        } catch (_: Exception) {
            "Bands active: ${eq.numberOfBands}"
        }
    }
}
