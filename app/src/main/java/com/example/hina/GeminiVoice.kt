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
    // Awaaz ya model badalna ho toh sirf yeh 3 lines badlo
    const val MODEL = "gemini-3.8-flash-lite-tts"
    const val VOICE = "Achernar"
    const val STYLE = "Say in a soft, calm, gentle, sweet voice: "

    @Volatile
    private var generation = 0

    // Aakhri galti ka naam (screen par dikhane ke liye)
    @Volatile
    var lastError: String = ""

    private class Piece(val pcm: ByteArray?, val failedText: String?, val rate: Int)

    // Chal rahi awaaz rok deta hai
    fun stop() {
        generation++
    }

    fun speak(apiKey: String, text: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        generation++
        val my = generation
        lastError = ""
        val chunks = split(text)
        val queue = LinkedBlockingQueue<Piece>()

        // Ek thread tukde-tukde mein awaaz banata hai
        Thread {
            var i = 0
            while (i < chunks.size && my == generation) {
                try {
                    val r = fetch(apiKey, chunks[i])
                    queue.put(Piece(r.first, null, r.second))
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

        // Dusra thread jaise-jaise awaaz aati hai, bajata jata hai
        Thread {
            var track: AudioTrack? = null
            var frames = 0
            var failed = false
            try {
                while (my == generation) {
                    val p = queue.take()
                    val pcm = p.pcm
                    if (pcm != null) {
                        var t = track
                        if (t == null) {
                            t = makeTrack(p.rate)
                            t.play()
                            track = t
                        }
                        var off = 0
                        while (off < pcm.size && my == generation) {
                            val n = minOf(4096, pcm.size - off)
                            val w = t.write(pcm, off, n)
                            if (w <= 0) break
                            off += w
                        }
                        frames += pcm.size / 2
                    } else {
                        val rest = p.failedText
                        if (rest != null) {
                            failed = true
                            onFail(rest)
                        }
                        break
                    }
                }
                val t2 = track
                if (t2 != null && my == generation) {
                    t2.stop()
                    var waited = 0
                    while (t2.playbackHeadPosition < frames && my == generation && waited < 800) {
                        Thread.sleep(50)
                        waited++
                    }
                }
            } catch (e: Exception) {
            } finally {
                try {
                    track?.release()
                } catch (e: Exception) {
                }
            }
            if (my == generation && !failed) onDone()
        }.start()
    }

    private fun makeTrack(rate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        return AudioTrack.Builder()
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
            .setBufferSizeInBytes(minBuf * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    // Text ko chhote tukdon mein todta hai (pehla tukda chhota, taaki jaldi bolna shuru ho)
    private fun split(text: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in text) {
            sb.append(ch)
            val end = ch == '.' || ch == '?' || ch == '!' || ch == '।' || ch == '\n'
            val limit = if (out.isEmpty()) 40 else 160
            if (end && sb.length >= limit) {
                out.add(sb.toString().trim())
                sb.setLength(0)
            }
        }
        val last = sb.toString().trim()
        if (last.isNotEmpty()) out.add(last)
        val clean = out.filter { it.isNotEmpty() }
        if (clean.size <= 4) return clean
        val merged = ArrayList<String>(clean.subList(0, 3))
        merged.add(clean.subList(3, clean.size).joinToString(" "))
        return merged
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
        val part = JSONObject().put("text", STYLE + text)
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
