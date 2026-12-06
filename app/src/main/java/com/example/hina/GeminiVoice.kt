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
import java.util.concurrent.TimeUnit

object GeminiVoice {
    // Awaaz ya model badalna ho toh sirf yeh 3 lines badlo
    const val MODEL = "gemini-3.8-flash-lite-tts"
    const val VOICE = "Achernar"
    const val STYLE = ""
    // Isse lambe jawab phone ki awaaz mein bolenge (Gemini ki free limit bachane ke liye)
    const val MAX_CHARS = 450

    @Volatile
    private var generation = 0

    // Aakhri galti ka naam (screen par dikhane ke liye)
    @Volatile
    var lastError: String = ""

    // 429 aane par kuch der Gemini ko dobara nahi bulate
    @Volatile
    private var blockedUntil = 0L

    private class Piece(val pcm: ByteArray?, val failedText: String?, val rate: Int)

    // Chal rahi awaaz rok deta hai
    fun stop() {
        generation++
    }

    fun speak(apiKey: String, text: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        generation++
        val my = generation
        lastError = ""
        if (System.currentTimeMillis() < blockedUntil) {
            lastError = "error 429"
            onFail(text)
            return
        }
        if (text.length > MAX_CHARS) {
            lastError = "lamba jawab"
            onFail(text)
            return
        }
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
                    if (lastError == "error 429") {
                        blockedUntil = System.currentTimeMillis() + 120000L
                    }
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
            // 60 millisecond ki khaamoshi (24000 Hz, mono, 16 bit)
            val silence = ByteArray(2880)
            try {
                while (my == generation) {
                    val p = queue.poll(40, TimeUnit.MILLISECONDS)
                    if (p == null) {
                        // Agle tukde ka intezaar: khaamoshi bharte raho, taaki garaj ya khich-khich na aaye
                        val st = track
                        if (st != null) {
                            val sw = st.write(silence, 0, silence.size)
                            if (sw > 0) frames += sw / 2
                        }
                        continue
                    }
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

    // Ek jawab = Gemini ko ek hi request (free limit bachane ke liye)
    private fun split(text: String): List<String> {
        return listOf(text.trim())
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
