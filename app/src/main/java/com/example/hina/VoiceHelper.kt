package com.example.hina

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

object VoiceHelper {

    private const val PREF = "hina"
    private const val SAMPLE = "Hello! Main Hina hoon. Meri awaaz kaisi lag rahi hai?"

    // Saved awaaz, speed aur pitch wapas lagata hai (app khulte hi chalta hai)
    fun applySaved(context: Context, tts: TextToSpeech?) {
        if (tts == null) return
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val name = p.getString("voice_name", "") ?: ""
        if (name.isNotEmpty()) {
            val all = tts.voices
            if (all != null) {
                for (v in all) {
                    if (v.name == name) {
                        tts.setVoice(v)
                    }
                }
            }
        }
        tts.setSpeechRate(p.getFloat("voice_rate", 1.0f))
        tts.setPitch(p.getFloat("voice_pitch", 1.0f))
    }

    private fun usableVoices(tts: TextToSpeech): List<Voice> {
        val out = ArrayList<Voice>()
        val all = tts.voices ?: return out
        for (v in all) {
            val lang = v.locale.language
            val missing = v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            if ((lang == "hi" || lang == "en") && !missing) {
                out.add(v)
            }
        }
        out.sortWith(compareBy<Voice>({ it.locale.language != "hi" }, { it.name }))
        return out
    }

    fun showMenu(activity: Activity, tts: TextToSpeech?) {
        if (tts == null) return
        val items = arrayOf("Awaaz chuno", "Speed badlo", "Pitch badlo (patli ya bhaari)", "Reset")
        AlertDialog.Builder(activity)
            .setTitle("Hina ki awaaz")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showPicker(activity, tts)
                    1 -> showChoice(
                        activity, tts, "voice_rate",
                        arrayOf("Dheemi", "Normal", "Thodi tez", "Tez"),
                        floatArrayOf(0.8f, 1.0f, 1.15f, 1.3f)
                    )
                    2 -> showChoice(
                        activity, tts, "voice_pitch",
                        arrayOf("Bhaari", "Normal", "Patli", "Cute (bahut patli)"),
                        floatArrayOf(0.8f, 1.0f, 1.2f, 1.4f)
                    )
                    else -> {
                        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                            .remove("voice_name").remove("voice_rate").remove("voice_pitch").apply()
                        val dv = tts.defaultVoice
                        if (dv != null) tts.setVoice(dv)
                        tts.setSpeechRate(1.0f)
                        tts.setPitch(1.0f)
                        tts.speak(SAMPLE, TextToSpeech.QUEUE_FLUSH, null, "hina_preview")
                    }
                }
            }
            .setNegativeButton("Band karo", null)
            .show()
    }

    private fun showPicker(activity: Activity, tts: TextToSpeech) {
        val voices = usableVoices(tts)
        if (voices.isEmpty()) {
            AlertDialog.Builder(activity)
                .setTitle("Koi awaaz nahi mili")
                .setMessage("Phone Settings mein Text-to-speech mein jaake Hindi voice data install karo.")
                .setPositiveButton("Theek hai", null)
                .show()
            return
        }
        val labels = Array(voices.size) { i ->
            val v = voices[i]
            val net = if (v.isNetworkConnectionRequired) "online" else "offline"
            "Awaaz " + (i + 1) + "  (" + v.locale.displayName + ", " + net + ")"
        }
        var chosen = -1
        AlertDialog.Builder(activity)
            .setTitle("Tap karke suno, phir 'Yeh rakho'")
            .setSingleChoiceItems(labels, -1) { _, which ->
                chosen = which
                tts.setVoice(voices[which])
                tts.speak(SAMPLE, TextToSpeech.QUEUE_FLUSH, null, "hina_preview")
            }
            .setPositiveButton("Yeh rakho") { _, _ ->
                if (chosen >= 0) {
                    activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                        .putString("voice_name", voices[chosen].name).apply()
                }
                applySaved(activity, tts)
            }
            .setNegativeButton("Wapas") { _, _ ->
                applySaved(activity, tts)
            }
            .show()
    }

    private fun showChoice(
        activity: Activity,
        tts: TextToSpeech,
        key: String,
        labels: Array<String>,
        values: FloatArray
    ) {
        AlertDialog.Builder(activity)
            .setTitle("Chuno")
            .setItems(labels) { _, which ->
                activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putFloat(key, values[which]).apply()
                applySaved(activity, tts)
                tts.speak(SAMPLE, TextToSpeech.QUEUE_FLUSH, null, "hina_preview")
            }
            .show()
    }
}
