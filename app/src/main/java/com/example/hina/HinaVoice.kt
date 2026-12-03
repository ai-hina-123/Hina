package com.example.hina

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * ElevenLabs speech playback.
 * The API key and voice ID are supplied at runtime from the app's private settings.
 * No credentials are embedded in this source file.
 */
object HinaVoice {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var requestToken = 0
    private var player: MediaPlayer? = null

    fun stop() {
        val oldPlayer = synchronized(this) {
            requestToken += 1
            val old = player
            player = null
            old
        }
        release(oldPlayer)
    }

    fun speak(
        context: Context,
        text: String,
        apiKey: String,
        voiceId: String,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        val token = synchronized(this) {
            requestToken += 1
            val old = player
            player = null
            release(old)
            requestToken
        }

        Thread {
            var connection: HttpURLConnection? = null
            var audioFile: File? = null
            try {
                val url = URL(
                    "https://api.elevenlabs.io/v1/text-to-speech/" +
                        voiceId.trim() + "?output_format=mp3_44100_128"
                )
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 45000
                    doOutput = true
                    setRequestProperty("xi-api-key", apiKey.trim())
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "audio/mpeg")
                }

                val body = JSONObject()
                    .put("text", text)
                    .put("model_id", "eleven_multilingual_v2")
                    .put(
                        "voice_settings",
                        JSONObject()
                            .put("stability", 0.55)
                            .put("similarity_boost", 0.75)
                            .put("style", 0.25)
                            .put("use_speaker_boost", true)
                    )

                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    val detail = connection.errorStream?.bufferedReader()?.use {
                        it.readText()
                    }?.take(240).orEmpty()
                    throw IOException(
                        "ElevenLabs HTTP $responseCode" +
                            if (detail.isBlank()) "" else ": $detail"
                    )
                }

                audioFile = File(context.cacheDir, "hina-voice-$token.mp3")
                connection.inputStream.use { input ->
                    audioFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                val readyFile = audioFile
                mainHandler.post {
                    val stillCurrent = synchronized(this) { token == requestToken }
                    if (!stillCurrent) {
                        readyFile.delete()
                        return@post
                    }

                    try {
                        val mediaPlayer = MediaPlayer()
                        synchronized(this) { player = mediaPlayer }
                        mediaPlayer.setDataSource(readyFile.absolutePath)
                        mediaPlayer.setOnPreparedListener { prepared ->
                            val valid = synchronized(this) {
                                token == requestToken && player === prepared
                            }
                            if (valid) {
                                prepared.start()
                            } else {
                                release(prepared)
                                readyFile.delete()
                            }
                        }
                        mediaPlayer.setOnCompletionListener { completed ->
                            synchronized(this) {
                                if (player === completed) player = null
                            }
                            release(completed)
                            readyFile.delete()
                            onDone()
                        }
                        mediaPlayer.setOnErrorListener { failed, _, _ ->
                            synchronized(this) {
                                if (player === failed) player = null
                            }
                            release(failed)
                            readyFile.delete()
                            onError("Audio playback failed")
                            true
                        }
                        mediaPlayer.prepareAsync()
                    } catch (e: Exception) {
                        readyFile.delete()
                        onError(e.message ?: "Audio playback failed")
                    }
                }
            } catch (e: Exception) {
                audioFile?.delete()
                mainHandler.post {
                    val stillCurrent = synchronized(this) { token == requestToken }
                    if (stillCurrent) {
                        onError(e.message ?: "ElevenLabs request failed")
                    }
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun release(mediaPlayer: MediaPlayer?) {
        if (mediaPlayer == null) return
        try {
            if (mediaPlayer.isPlaying) mediaPlayer.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer.release()
        } catch (_: Exception) {
        }
    }
}
