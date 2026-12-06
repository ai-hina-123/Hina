package com.example.hina

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue

object GeminiVoice {
    const val MODEL = "gemini-3.8-flash-lite-tts"
    const val VOICE = "Achernar"
    const val STYLE = ""

    @Volatile
    private var generation = 0

    @Volatile
    var lastError: String = ""
        private set

    private class Piece(val pcm: ByteArray?, val failedText: String?, val rate: Int)

    fun stop() {
        generation++
    }

    fun speak(apiKey: String, text: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        lastError = ""
        generation++
        val my = generation
        val chunks = split(text)
        val queue = LinkedBlockingQueue<Piece>()

        Thread {
            var i = 0
            while (i < chunks.size && my == generation) {
                try {
                    val r = fetch(apiKey, chunks[i])
                    val cleanPcm = applyFade(r.first, r.second)
                    queue.put(Piece(cleanPcm, null, r.second))
                } catch (e: Exception) {
                    lastError = e.message ?: e.javaClass.simpleName
                    val rest = chunks.subList(i, chunks.size).joinToString(" ")
                    queue.put(Piece(null, rest, 24000))
                    return@Thread
                }
                i++
            }
            queue.put(Piece(null, null, 24000))
        }.start()

        Thread {
            var failed = false
            try {
                while (my == generation) {
                    val p = queue.take()
                    val pcm = p.pcm
                    if (pcm != null) {
                        if (pcm.size >= 2) {
                            playStatic(pcm, p.rate, my)
                        }
                    } else {
                        val rest = p.failedText
                        if (rest != null) {
                            failed = true
                            onFail(rest)
                        }
                        break
                    }
                }
            } catch (_: Exception) {
            }
            if (my == generation && !failed) onDone()
        }.start()
    }

    private fun playStatic(pcm: ByteArray, rate: Int, my: Int) {
        val totalFrames = pcm.size / 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            val expectedMs = totalFrames * 1000L / rate.toLong()
            var waited = 0L
            while (my == generation && track.playbackHeadPosition < totalFrames && waited < expectedMs + 1500L) {
                Thread.sleep(30)
                waited += 30
            }
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun applyFade(pcm: ByteArray, rate: Int): ByteArray {
        val evenLen = pcm.size - (pcm.size % 2)
        if (evenLen <= 0) return ByteArray(0)
        val out = if (evenLen == pcm.size) pcm else pcm.copyOf(evenLen)
        val totalSamples = out.size / 2
        val fadeSamples = minOf(rate / 100, totalSamples / 4)
        for (i in 0 until fadeSamples) {
            val gain = i.toFloat() / fadeSamples.toFloat()
            scaleSample(out, i, gain)
            scaleSample(out, totalSamples - 1 - i, gain)
        }
        return out
    }

    private fun scaleSample(buf: ByteArray, sampleIndex: Int, gain: Float) {
        val idx = sampleIndex * 2
        val lo = buf[idx].toInt() and 0xFF
        val hi = buf[idx + 1].toInt()
        val sample = ((hi shl 8) or lo).toShort()
        val scaled = (sample * gain).toInt().toShort()
        buf[idx] = (scaled.toInt() and 0xFF).toByte()
        buf[idx + 1] = ((scaled.toInt() shr 8) and 0xFF).toByte()
    }

    private fun split(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.length <= 220) return listOf(trimmed)

        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in trimmed) {
            sb.append(ch)
            val end = ch == '.' || ch == '?' || ch == '!' || ch == '।' || ch == '\n'
            if (end && sb.length >= 180) {
                out.add(sb.toString().trim())
                sb.setLength(0)
            }
        }
        val last = sb.toString().trim()
        if (last.isNotEmpty()) out.add(last)
        return out.filter { it.isNotEmpty() }
    }

    private fun fetch(apiKey: String, text: String): Pair<ByteArray, Int> {
        val conn = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"
        ).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-goog-api-key", apiKey)
        conn.connectTimeout = 15000
        conn.readTimeout = 40000
        conn.doOutput = true

        val voiceName = JSONObject().put("voiceName", VOICE)
        val voiceConfig = JSONObject().put("prebuiltVoiceConfig", voiceName)
        val speechConfig = JSONObject().put("voiceConfig", voiceConfig)
        val genConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)
        val promptText = if (STYLE.isNotEmpty()) STYLE + text else text
        val part = JSONObject().put("text", promptText)
        val content = JSONObject().put("parts", JSONArray().put(part))
        val body = JSONObject()
            .put("contents", JSONArray().put(content))
            .put("generationConfig", genConfig)

        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        if (code != 200) throw RuntimeException("error " + code)
        val reply = conn.inputStream.bufferedReader().use { it.readText() }
        val inline = JSONObject(reply)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
            .getJSONObject("inlineData")
        val pcm = Base64.decode(inline.getString("data"), Base64.DEFAULT)
        val mime = inline.optString("mimeType", "")
        val m = Regex("rate=(\\d+)").find(mime)
        val rate = m?.groupValues?.get(1)?.toInt() ?: 24000
        return Pair(pcm, rate)
    }
}
