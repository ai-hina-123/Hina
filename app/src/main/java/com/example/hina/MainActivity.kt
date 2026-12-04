package com.example.hina

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), RecognitionListener {

    private lateinit var avatar: AvatarView
    private lateinit var status: TextView
    private lateinit var subtitle: TextView
    private lateinit var replyView: TextView
    private lateinit var greetingView: TextView
    private lateinit var infoView: TextView
    private lateinit var keyStatus: TextView
    private lateinit var mainArea: LinearLayout
    private lateinit var settingsArea: ScrollView
    private lateinit var input: EditText
    private val imgButtons = ArrayList<Button>()
    private var recognizer: SpeechRecognizer? = null
    private var localTts: TextToSpeech? = null
    @Volatile private var localTtsReady = false
    private var micButton: Button? = null

    // Yahan apna pehla naam ya nickname likh sakte ho
    private val userName = "dost"

    private var streak = 1
    private var mode = "normal"

    // Flow ki state: 0 = normal, 1 = naam, 2 = message, 3 = confirm, 5 = gaana
    private var state = 0
    private var pendingName = ""
    private var pendingNumber = ""
    private var pendingMsg = ""
    private var nameTries = 0
    private var retries = 0

    @Volatile
    private var listenAfter = false

    @Volatile
    private var continuousListening = false

    private var lastGentlePromptAt = 0L
    private val speechHandler = Handler(Looper.getMainLooper())
    private val restartListeningTask = Runnable {
        if (continuousListening || listenAfter || state != 0) {
            startListening()
        }
    }

    private val imgLabels = arrayOf(
        "1. Normal (aankhein khuli)",
        "2. Palak (aankhein band)",
        "3. Khushi (badi muskaan)",
        "4. Soch mein"
    )

    private val greetings = listOf(
        "Heyyy NAME! Kaise ho? Aaj kya plan hai?",
        "Arre NAME! Finally yaad aayi meri!",
        "Hello hello! Padhai ho gayi ya bahana dhundh rahe ho?",
        "Hii NAME! Main ready hoon, bolo kya karna hai?"
    )

    private val greetWords = setOf(
        "hello", "hi", "hey", "hii", "hlo", "namaste", "hina",
        "हेलो", "हैलो", "हाय", "नमस्ते", "हिना", "हलो", "हे"
    )

    private val aliases = mapOf(
        "व्हाट्सएप" to "whatsapp",
        "व्हाट्सऐप" to "whatsapp",
        "वॉट्सऐप" to "whatsapp",
        "वाट्सएप" to "whatsapp",
        "वॉट्सएप" to "whatsapp",
        "यूट्यूब" to "youtube",
        "यू ट्यूब" to "youtube",
        "फ्लिपकार्ट" to "flipkart",
        "फ्लिपकार्ड" to "flipkart",
        "इंस्टाग्राम" to "instagram",
        "फेसबुक" to "facebook",
        "क्रोम" to "chrome",
        "कैमरा" to "camera",
        "गैलरी" to "gallery",
        "सेटिंग्स" to "settings",
        "सेटिंग" to "settings",
        "जीमेल" to "gmail",
        "गूगल" to "google",
        "मैप्स" to "maps",
        "टेलीग्राम" to "telegram",
        "स्नैपचैट" to "snapchat",
        "कैलकुलेटर" to "calculator",
        "घड़ी" to "clock"
    )

    private val openWords = listOf(
        "kholo", "khol", "open", "launch", "start", "chalu", "खोलो", "खोल", "चालू", "ओपन"
    )

    private val volumeWords = listOf(
        "volume", "awaz", "awaaz", "आवाज", "वॉल्यूम", "वोल्यूम", "वाल्यूम"
    )

    private val msgWords = listOf("message", "msg", "मैसेज", "मेसेज", "संदेश")
    private val sendWords = listOf("bhej", "भेज", "send", "सेंड", "likh", "लिख")

    private val linkWords = setOf(
        "ki", "कि", "की", "likho", "लिखो", "bolo", "बोलो", "that"
    )

    private val nameNoise = setOf(
        "whatsapp", "aur", "और", "par", "pe", "पर", "पे", "me", "mein", "में",
        "hina", "हिना", "hey", "hello", "hi", "ek", "एक", "ye", "ये", "yeh",
        "please", "plz", "pls", "zara", "mujhe", "मुझे", "meri", "मेरी", "mere", "मेरे",
        "apni", "अपनी", "apne", "अपने", "mera", "मेरा", "ko", "को", "to", "toh", "तो",
        "ab", "अब", "wapas", "वापस", "chat", "चैट"
    )

    private val relations = listOf(
        listOf("mom", "mummy", "mum", "mother", "maa", "mama", "मॉम", "मोम", "मम्मी", "माँ", "मां", "मम्मा"),
        listOf("dad", "papa", "pappa", "daddy", "father", "पापा", "डैड", "डैडी", "पिताजी"),
        listOf("bhai", "bhaiya", "brother", "भाई", "भैया"),
        listOf("didi", "sister", "behen", "बहन", "दीदी")
    )

    private val stopWords = setOf(
        "youtube", "flipkart", "yt", "hina", "हिना", "hey", "hello",
        "par", "pe", "me", "mein", "में", "पर", "पे",
        "search", "serch", "सर्च", "kar", "karo", "kro", "करो", "कर", "kardo",
        "dhundo", "dhoondo", "ढूंढो", "ढूँढो", "khojo", "खोजो", "dhundh", "ढूंढ", "ढूँढ",
        "play", "chalao", "chala", "चलाओ", "चला", "laga", "lagao", "लगाओ", "लगा",
        "do", "दो", "mujhe", "मुझे", "zara", "please", "pls", "plz"
    )

    private val cancelWords = setOf(
        "cancel", "cancel karo", "cancel kar do", "रहने दो", "rehne do",
        "छोड़ो", "chhodo", "रुको", "ruko"
    )
    private val yesWords = listOf(
        "haan", "han", "ha", "yes", "ok", "okay", "bhej", "kar do", "kardo",
        "हाँ", "हां", "हा", "ठीक", "भेज", "जी"
    )
    private val noWords = listOf(
        "nahi", "nahin", "no", "cancel", "mat", "नहीं", "मत", "रुको", "ruko"
    )

    private fun prefs(): SharedPreferences {
        return getSharedPreferences("hina", Context.MODE_PRIVATE)
    }

    private fun dp(v: Int): Int {
        return (v * resources.displayMetrics.density).toInt()
    }

    // ---------- Screen banana ----------

    private fun roundBg(fill: String, stroke: String, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Color.parseColor(fill))
        g.cornerRadius = dp(radiusDp).toFloat()
        g.setStroke(dp(1), Color.parseColor(stroke))
        return g
    }

    private fun makeButton(label: String): Button {
        val b = Button(this)
        b.text = label
        b.setAllCaps(false)
        b.setTextColor(Color.WHITE)
        b.minHeight = 0
        b.minimumHeight = 0
        b.background = roundBg("#16264D", "#00B8D9", 22)
        return b
    }

    private fun makeLabel(text: String, sizeSp: Float, color: String): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = sizeSp
        t.setTextColor(Color.parseColor(color))
        return t
    }

    private fun buildSettings(): ScrollView {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(8), dp(8), dp(8), dp(8))

        val title = makeLabel("Settings", 22f, "#FFFFFF")
        title.setTypeface(null, Typeface.BOLD)
        col.addView(title)

        val keyLabel = makeLabel("AI brain key (Gemini)", 15f, "#7FDBFF")
        keyLabel.setPadding(0, dp(16), 0, dp(4))
        col.addView(keyLabel)

        keyStatus = makeLabel("", 13f, "#B0BEC5")
        col.addView(keyStatus)

        val keyBox = EditText(this)
        keyBox.hint = "Key yahan paste karo"
        keyBox.setHintTextColor(Color.GRAY)
        keyBox.setTextColor(Color.WHITE)
        keyBox.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        keyBox.setSingleLine(true)
        col.addView(keyBox)

        val saveBtn = makeButton("Key save karo")
        saveBtn.setOnClickListener {
            val k = keyBox.text.toString().trim()
            if (k.isNotEmpty()) {
                prefs().edit().putString("gkey", k).apply()
                keyBox.setText("")
                refreshKeyStatus()
            }
        }
        col.addView(saveBtn)

        val voiceTitle = makeLabel("Free offline neural voice (HayaiTTS)", 15f, "#7FDBFF")
        voiceTitle.setPadding(0, dp(24), 0, dp(4))
        col.addView(voiceTitle)

        val voiceInfo = makeLabel(
            "Hina ab phone ke selected Text-to-Speech engine se bolegi. Better neural voice ke liye HayaiTTS install karo, phir Android Text-to-speech settings mein HayaiTTS select karke Hindi female voice download karo. Suggested Hindi voice: Priyamvada (Piper).",
            13f,
            "#B0BEC5"
        )
        col.addView(voiceInfo)

        val testVoiceBtn = makeButton("Hina offline voice test")
        testVoiceBtn.setOnClickListener {
            speak("Namaste! Main Hina hoon. Ab main offline voice mein baat kar sakti hoon.")
        }
        col.addView(testVoiceBtn)

        val imgTitle = makeLabel("Hina ki 4 images (gallery se chuno)", 15f, "#7FDBFF")
        imgTitle.setPadding(0, dp(24), 0, dp(4))
        col.addView(imgTitle)

        for (i in 0 until 4) {
            val exists = File(filesDir, "hina_img_" + i + ".jpg").exists()
            val b = makeButton(imgLabels[i] + (if (exists) "  ✅" else ""))
            b.setOnClickListener { pickImage(i) }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(6)
            col.addView(b, lp)
            imgButtons.add(b)
        }

        val back = makeButton("Wapas jao")
        val lpb = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lpb.topMargin = dp(24)
        back.setOnClickListener { toggleSettings() }
        col.addView(back, lpb)

        sv.addView(col)
        refreshKeyStatus()
        return sv
    }

    private fun refreshKeyStatus() {
        val k = prefs().getString("gkey", "") ?: ""
        keyStatus.text = if (k.isEmpty()) "Key abhi nahi hai" else "Key saved hai ✅"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        streak = updateStreak()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#0A0F1E"))
        root.setPadding(dp(12), dp(32), dp(12), dp(12))
        root.setOnApplyWindowInsetsListener { v, insets ->
            var top = 0
            var bottom = 0
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                top = bars.top
                bottom = maxOf(bars.bottom, ime.bottom)
            } else {
                top = insets.systemWindowInsetTop
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(dp(12), top + dp(8), dp(12), bottom + dp(8))
            insets
        }

        // Upar ka header
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val titleCol = LinearLayout(this)
        titleCol.orientation = LinearLayout.VERTICAL
        greetingView = makeLabel("", 20f, "#FFFFFF")
        greetingView.setTypeface(null, Typeface.BOLD)
        infoView = makeLabel("", 13f, "#7FDBFF")
        titleCol.addView(greetingView)
        titleCol.addView(infoView)
        val gear = TextView(this)
        gear.text = "⚙️"
        gear.textSize = 26f
        gear.setPadding(dp(12), dp(4), dp(4), dp(4))
        gear.setOnClickListener { toggleSettings() }
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(gear)

        // Beech ka hissa: avatar, subtitle, jawab, quick buttons
        mainArea = LinearLayout(this)
        mainArea.orientation = LinearLayout.VERTICAL

        avatar = AvatarView(this)

        subtitle = makeLabel("", 14f, "#7FDBFF")
        subtitle.gravity = Gravity.CENTER
        subtitle.setPadding(0, dp(6), 0, dp(2))

        status = makeLabel("Mic dabao ya type karke bhejo", 12f, "#78909C")
        status.gravity = Gravity.CENTER

        replyView = makeLabel("", 16f, "#FFFFFF")
        replyView.setPadding(dp(8), dp(4), dp(8), dp(4))
        val scroll = ScrollView(this)
        scroll.addView(replyView)

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        val study = makeButton("📚 Study")
        val music = makeButton("🎵 Music")
        val vent = makeButton("💬 Dil ki baat")
        study.setOnClickListener { onStudyClick() }
        music.setOnClickListener { onMusicClick() }
        vent.setOnClickListener { onVentClick() }
        for (b in listOf(study, music, vent)) {
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), dp(4), dp(3), dp(4))
            chips.addView(b, lp)
        }

        mainArea.addView(avatar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        mainArea.addView(subtitle)
        mainArea.addView(status)
        mainArea.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.45f))
        mainArea.addView(chips)

        settingsArea = buildSettings()
        settingsArea.visibility = View.GONE

        // Neeche ka bar: file, text, send, mic
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL

        val attach = makeButton("📎")
        attach.setPadding(0, 0, 0, 0)
        attach.setOnClickListener {
            status.text = "File bhejna agle update mein aayega"
        }

        input = EditText(this)
        input.hint = "Hina se kuch poocho..."
        input.setHintTextColor(Color.GRAY)
        input.setTextColor(Color.WHITE)
        input.maxLines = 3
        input.background = roundBg("#101B3A", "#1F3A6E", 22)
        input.setPadding(dp(16), dp(10), dp(16), dp(10))

        val send = makeButton("➤")
        send.setPadding(0, 0, 0, 0)
        send.setOnClickListener { sendTyped() }

        val mic = makeButton("🎙️")
        micButton = mic
        mic.setPadding(0, 0, 0, 0)
        mic.background = roundBg("#0097A7", "#00E5FF", 28)
        mic.setOnClickListener {
            if (continuousListening) {
                stopContinuousListening()
                status.text = "Mic band hai"
            } else {
                continuousListening = true
                listenAfter = false
                micButton?.text = "⏹️"
                startListening()
            }
        }

        val lpSmall = LinearLayout.LayoutParams(dp(46), dp(46))
        lpSmall.setMargins(dp(2), 0, dp(2), 0)
        val lpSend = LinearLayout.LayoutParams(dp(46), dp(46))
        lpSend.setMargins(dp(2), 0, dp(2), 0)
        val lpMic = LinearLayout.LayoutParams(dp(56), dp(56))
        lpMic.setMargins(dp(2), 0, 0, 0)
        val lpInput = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lpInput.setMargins(dp(4), 0, dp(4), 0)
        bar.addView(attach, lpSmall)
        bar.addView(input, lpInput)
        bar.addView(send, lpSend)
        bar.addView(mic, lpMic)

        root.addView(header)
        root.addView(mainArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(settingsArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bar)
        setContentView(root)

        updateHeader()
        avatar.happy()
        avatar.say("Hello! Main Hina hoon")


    }

    private fun toggleSettings() {
        if (settingsArea.visibility == View.VISIBLE) {
            settingsArea.visibility = View.GONE
            mainArea.visibility = View.VISIBLE
        } else {
            settingsArea.visibility = View.VISIBLE
            mainArea.visibility = View.GONE
        }
    }

    private fun greetingText(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else if (h < 21) "Good evening" else "Good night"
        return g + ", " + userName + "!"
    }

    private fun updateHeader() {
        greetingView.text = greetingText()
        val modeText = if (mode == "study") "  •  Study mode" else if (mode == "vent") "  •  Dil ki baat" else ""
        val date = SimpleDateFormat("EEE, d MMM", Locale.ENGLISH).format(Date())
        infoView.text = date + "  •  🔥 " + streak + " din" + modeText
    }

    private fun updateStreak(): Int {
        val today = java.time.LocalDate.now().toEpochDay()
        val last = prefs().getLong("last_day", -1L)
        var s = prefs().getInt("streak", 0)
        if (last != today) {
            s = if (last == today - 1) s + 1 else 1
            prefs().edit().putLong("last_day", today).putInt("streak", s).apply()
        }
        return s
    }

    // ---------- Modes aur quick buttons ----------

    private fun setMode(m: String) {
        mode = m
        HinaBrain.reset()
        resetFlow()
        updateHeader()
    }

    private fun onStudyClick() {
        if (mode == "study") {
            setMode("normal")
            show("Study mode band. Ab normal baat karte hain!")
            return
        }
        setMode("study")
        listenAfter = true
        show("Study mode on! Kaunsa subject ya topic padhna hai?")
    }

    private fun onVentClick() {
        if (mode == "vent") {
            setMode("normal")
            show("Theek hai, normal mode wapas. Main yahin hoon jab bhi baat karni ho.")
            return
        }
        setMode("vent")
        listenAfter = true
        show("Main sun rahi hoon. Bolo, kya chal raha hai?")
    }

    private fun onMusicClick() {
        resetFlow()
        state = 5
        listenAfter = true
        show("Kaunsa gaana chalau? Naam bolo.")
    }

    // ---------- Gallery se avatar images ----------

    private fun pickImage(slot: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        startActivityForResult(i, 100 + slot)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode in 100..103 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) saveAvatarImage(requestCode - 100, uri)
        }
    }

    private fun saveAvatarImage(slot: Int, uri: Uri) {
        try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 900) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (bmp == null) {
                status.text = "Image nahi khuli, dusri try karo"
                return
            }
            var out: Bitmap = bmp
            if (bmp.width > 900) {
                val nh = (bmp.height * 900f / bmp.width).toInt()
                out = Bitmap.createScaledBitmap(bmp, 900, nh, true)
            }
            FileOutputStream(File(filesDir, "hina_img_" + slot + ".jpg")).use {
                out.compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
            avatar.reloadImages()
            if (slot < imgButtons.size) {
                imgButtons[slot].text = imgLabels[slot] + "  ✅"
            }
            status.text = "Image save ho gayi"
        } catch (e: Exception) {
            status.text = "Image save nahi hui"
        }
    }
    // ---------- Sunna aur bolna ----------

    private fun scheduleListening(delayMs: Long = 450L) {
        speechHandler.removeCallbacks(restartListeningTask)
        speechHandler.postDelayed(restartListeningTask, delayMs)
    }

    private fun stopContinuousListening() {
        continuousListening = false
        listenAfter = false
        resetFlow()
        speechHandler.removeCallbacks(restartListeningTask)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        micButton?.text = "🎙️"
        avatar.setMood(0)
    }

    private fun onSpeechFinished() {
        avatar.setMood(0)
        if (continuousListening || listenAfter || state != 0) {
            listenAfter = false
            scheduleListening(450L)
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Is phone mein speech recognition available nahi hai"
            stopContinuousListening()
            return
        }

        // Android SpeechRecognizer ek utterance ke baad session complete karta hai.
        // Isliye har result/error ke baad ek naya session start karte hain.
        try {
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(this)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (state == 1) "en-IN" else "hi-IN")
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

            recognizer?.startListening(intent)
            avatar.setMood(1)
            micButton?.text = if (continuousListening) "⏹️" else "🎙️"
            status.text = if (continuousListening) {
                "Sun rahi hoon... rokne ke liye Stop bolo"
            } else {
                "Sun rahi hoon..."
            }
        } catch (e: Exception) {
            status.text = "Mic dobara start kar rahi hoon..."
            if (continuousListening || state != 0) scheduleListening(1000L)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (requestCode == 2) {
            status.text = if (granted) "Contacts mil gaye, ab dobara bolo" else "Contacts ki permission chahiye"
            return
        }
        if (granted) {
            startListening()
        } else {
            stopContinuousListening()
            status.text = "Mic permission allow karni hogi"
        }
    }

    private fun speak(text: String) {
        avatar.setMood(3)
        HinaVoice.stop()
        status.text = "Hina ki offline voice ready ho rahi hai..."

        if (localTts == null) {
            localTts = TextToSpeech(this) { result ->
                runOnUiThread {
                    if (result == TextToSpeech.SUCCESS) {
                        val engine = localTts
                        val languageResult = engine?.setLanguage(Locale("hi", "IN"))
                        engine?.setSpeechRate(0.84f)
                        engine?.setPitch(1.08f)
                        localTtsReady = engine != null &&
                            languageResult != TextToSpeech.LANG_MISSING_DATA &&
                            languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                        if (localTtsReady) {
                            speakWithOfflineEngine(text)
                        } else {
                            avatar.setMood(0)
                            status.text = "Hindi voice installed nahi hai. HayaiTTS mein Hindi female voice download karo."
                            onSpeechFinished()
                        }
                    } else {
                        avatar.setMood(0)
                        status.text = "Phone ka TTS engine start nahi hua."
                        onSpeechFinished()
                    }
                }
            }
        } else if (localTtsReady) {
            speakWithOfflineEngine(text)
        } else {
            status.text = "Offline voice engine abhi load ho raha hai..."
        }
    }

    private fun speakWithOfflineEngine(text: String) {
        val engine = localTts ?: return

        // Long replies ko chhote natural sentence-parts mein bolna, taaki TTS beech mein na atke.
        val chunks = mutableListOf<String>()
        val sentences = text.trim().split(Regex("(?<=[.!?।])\\s+"))
        var current = StringBuilder()

        for (sentence in sentences) {
            val words = sentence.trim().split(Regex("\\s+"))
            for (word in words) {
                if (word.isBlank()) continue
                if (current.isNotEmpty() && current.length + word.length + 1 > 220) {
                    chunks.add(current.toString())
                    current = StringBuilder()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }
            if (current.isNotEmpty() && current.length > 0) {
                chunks.add(current.toString())
                current = StringBuilder()
            }
        }
        if (current.isNotEmpty()) chunks.add(current.toString())
        if (chunks.isEmpty()) return

        val utterancePrefix = "hina-${System.currentTimeMillis()}"
        val lastUtteranceId = "$utterancePrefix-${chunks.size - 1}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId == lastUtteranceId) {
                    runOnUiThread {
                        avatar.setMood(0)
                        status.text = if (continuousListening) "Sun rahi hoon..." else "Mic dabao ya type karke bhejo"
                        onSpeechFinished()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == lastUtteranceId) {
                    runOnUiThread {
                        avatar.setMood(0)
                        status.text = "Offline voice playback error. TTS settings mein voice check karo."
                        onSpeechFinished()
                    }
                }
            }
        })

        for ((index, chunk) in chunks.withIndex()) {
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "$utterancePrefix-$index"
            val result = engine.speak(chunk, queueMode, null, utteranceId)
            if (result == TextToSpeech.ERROR) {
                engine.stop()
                avatar.setMood(0)
                status.text = "Voice play nahi hui. Phone ke Text-to-speech settings mein voice check karo."
                onSpeechFinished()
                return
            }
        }
    }

    private fun show(reply: String) {
        replyView.text = reply
        avatar.say(reply)
        status.text = if (continuousListening) "Hina bol rahi hai..." else "Mic dabao ya type karke bhejo"
        speak(reply)
    }

    private fun sendTyped() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
        process(t)
    }

    private fun isStopListeningCommand(text: String): Boolean {
        val value = text.lowercase(Locale.ROOT).trim().replace(Regex("[.!?]+$"), "")
        val phrases = listOf(
            "stop", "stop listening", "stop mic", "mic band karo", "mic band kar do",
            "microphone band karo", "sunna band karo", "sunna band kar do",
            "bas karo", "bas ab", "ruko", "ruk jao",
            "रुको", "बस करो", "माइक बंद करो", "सुनना बंद करो"
        )
        return phrases.any { value == it || value.endsWith(" " + it) }
    }

    private fun process(text: String) {
        subtitle.text = "YOU: " + text
        if (isStopListeningCommand(text)) {
            stopContinuousListening()
            resetFlow()
            show("Theek hai, maine sunna band kar diya.")
            return
        }
        val local = handle(text)
        if (local != null) {
            show(local)
        } else {
            askBrain(text)
        }
    }

    private fun normalize(t: String): String {
        var s = t.lowercase(Locale.ROOT)
        for ((k, v) in aliases) {
            s = s.replace(k, v)
        }
        return s
    }

    private fun tokensOf(s: String): List<String> {
        return s.split(" ").map { it.trim(',', '.', '!', '?') }.filter { it.isNotEmpty() }
    }

    private fun extractQuery(s: String): String {
        return tokensOf(s)
            .filter { !stopWords.contains(it) && !openWords.contains(it) }
            .joinToString(" ")
    }

    private fun openLink(url: String, pkg: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.setPackage(pkg)
        try {
            startActivity(i)
        } catch (e: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun findApp(s: String): Pair<String, String>? {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN)
        intent.addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
        var best: Pair<String, String>? = null
        var bestLen = 0
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName) continue
            val label = ri.loadLabel(pm).toString()
            val l = label.lowercase(Locale.ROOT)
            if (l.length >= 3 && s.contains(l) && l.length > bestLen) {
                best = Pair(label, pkg)
                bestLen = l.length
            }
        }
        return best
    }

    // ---------- WhatsApp message ----------

    private fun candidates(name: String): List<String> {
        val n = name.trim().lowercase(Locale.ROOT)
        for (g in relations) {
            if (g.contains(n)) {
                return listOf(n) + g.filter { it != n }
            }
        }
        return listOf(n)
    }

    private fun queryContact(arg: String): Pair<String, String>? {
        val cur = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf(arg),
            null
        ) ?: return null
        var best: Pair<String, String>? = null
        cur.use { c ->
            if (c.moveToFirst()) {
                best = Pair(c.getString(0) ?: "", c.getString(1) ?: "")
            }
        }
        return best
    }

    private fun findContact(name: String): Pair<String, String>? {
        val cands = candidates(name)
        for (c in cands) {
            val r = queryContact(c)
            if (r != null) return r
        }
        for (c in cands) {
            val r = queryContact("%" + c + "%")
            if (r != null) return r
        }
        return null
    }

    private fun waNumber(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (d.length == 11 && d.startsWith("0")) d = d.substring(1)
        if (d.length == 10) d = "91" + d
        return d
    }

    private fun resetFlow() {
        state = 0
        pendingName = ""
        pendingNumber = ""
        pendingMsg = ""
        nameTries = 0
        retries = 0
    }

    // "mom ko message bhejo ki main late aaunga" se (naam, message) nikalta hai
    private fun parseWa(text: String): Pair<String, String> {
        val toks = tokensOf(text.lowercase(Locale.ROOT))
        val koIdx = toks.indexOfFirst { it == "ko" || it == "को" }
        val mi = toks.indexOfFirst { msgWords.contains(it) }
        val si = toks.indexOfFirst { t -> sendWords.any { t.startsWith(it) } }
        val idx = maxOf(mi, si)

        var name = ""
        var restStart = idx + 1
        if (koIdx > 0) {
            val nameStart = if (idx >= 0 && koIdx > idx) idx + 1 else 0
            val before = toks.subList(nameStart, koIdx).filter {
                !nameNoise.contains(it) && !openWords.contains(it) && !aliases.containsKey(it)
            }
            name = before.takeLast(2).joinToString(" ")
            restStart = if (koIdx > idx) koIdx + 1 else idx + 1
        }
        var rest: List<String> = emptyList()
        if (restStart >= 0 && restStart < toks.size) {
            rest = toks.subList(restStart, toks.size)
        }
        var k = 0
        while (k < rest.size && linkWords.contains(rest[k])) k++
        val msg = rest.subList(k, rest.size).joinToString(" ")
        return Pair(name, msg)
    }

    private fun resolveName(name: String): String {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            resetFlow()
            return "Contacts ki permission de do, phir dobara bolo"
        }
        val c = findContact(name)
        if (c == null) {
            nameTries++
            if (nameTries >= 3) {
                resetFlow()
                return "Contact nahi mil raha, cancel kar diya. Contacts mein naam check karo."
            }
            state = 1
            listenAfter = true
            return "Contact nahi mila. Naam English mein dobara bolo."
        }
        pendingName = c.first
        pendingNumber = waNumber(c.second)
        if (pendingMsg.isEmpty()) {
            state = 2
            listenAfter = true
            return pendingName + " ko kya likhun?"
        }
        state = 3
        listenAfter = true
        return pendingName + " ko bhejun: " + pendingMsg + ". Bhej doon?"
    }

    private fun startWa(text: String): String {
        val p = parseWa(text)
        pendingMsg = p.second
        if (p.first.isEmpty()) {
            state = 1
            listenAfter = true
            return "Kisko bhejna hai?"
        }
        return resolveName(p.first)
    }

    private fun handleFlow(text: String, s: String): String {
        val t = s.trim()
        if (cancelWords.contains(t)) {
            resetFlow()
            return "Theek hai, cancel kar diya"
        }
        if (state == 5) {
            var q = extractQuery(s)
            if (q.isEmpty()) q = text.trim()
            resetFlow()
            openLink(
                "https://www.youtube.com/results?search_query=" + Uri.encode(q),
                "com.google.android.youtube"
            )
            return "YouTube par " + q + " dhundh rahi hoon"
        }
        if (state == 1) {
            val name = text.trim().replace(Regex("(?i)\\s+ko$"), "")
            return resolveName(name)
        }
        if (state == 2) {
            pendingMsg = text.trim()
            state = 3
            listenAfter = true
            return pendingName + " ko bhejun: " + pendingMsg + ". Bhej doon?"
        }
        val yes = yesWords.any { t.contains(it) }
        val no = noWords.any { t.contains(it) }
        if (yes && !no) {
            openLink(
                "https://wa.me/" + pendingNumber + "?text=" + Uri.encode(pendingMsg),
                "com.whatsapp"
            )
            resetFlow()
            return "WhatsApp khol diya. Message likha hua hai, bas send dabao."
        }
        resetFlow()
        return "Theek hai, message nahi bheja."
    }
    // ---------- Main commands ----------

    // Local command ho toh jawab deta hai, nahi toh null (tab AI brain se poochte hain)
    private fun handle(text: String): String? {
        listenAfter = false
        val s = normalize(text)
        if (state != 0) return handleFlow(text, s)

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val isVolume = volumeWords.any { s.contains(it) }
        if (isVolume) {
            val up = listOf("badha", "बढ", "up", "zyada", "ज्यादा", "increase", "full")
            val down = listOf("kam", "कम", "down", "ghata", "घटा", "decrease", "low")
            if (up.any { s.contains(it) }) {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                return "Volume badha diya"
            }
            if (down.any { s.contains(it) }) {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                return "Volume kam kar diya"
            }
        }

        if (s.contains("home") || s.contains("होम")) {
            val h = Intent(Intent.ACTION_MAIN)
            h.addCategory(Intent.CATEGORY_HOME)
            h.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(h)
            return "Home screen par aa gayi"
        }

        if (msgWords.any { s.contains(it) } && sendWords.any { s.contains(it) }) {
            return startWa(text)
        }

        if (s.contains("youtube")) {
            val q = extractQuery(s)
            if (q.isNotEmpty()) {
                openLink(
                    "https://www.youtube.com/results?search_query=" + Uri.encode(q),
                    "com.google.android.youtube"
                )
                return "YouTube par " + q + " search kar rahi hoon"
            }
        }

        if (s.contains("flipkart")) {
            val q = extractQuery(s)
            if (q.isNotEmpty()) {
                openLink(
                    "https://www.flipkart.com/search?q=" + Uri.encode(q),
                    "com.flipkart.android"
                )
                return "Flipkart par " + q + " dhundh rahi hoon"
            }
        }

        val wantsOpen = openWords.any { s.contains(it) }
        if (wantsOpen) {
            val app = findApp(s)
            if (app != null) {
                val launch = packageManager.getLaunchIntentForPackage(app.second)
                if (launch != null) {
                    startActivity(launch)
                    return app.first + " khol diya"
                }
            }
            return "Mujhe woh app nahi mila"
        }

        val tokens = tokensOf(s)
        if (tokens.size <= 3 && tokens.any { greetWords.contains(it) }) {
            avatar.happy()
            return greetings.random().replace("NAME", userName)
        }

        return null
    }

    private fun askBrain(text: String) {
        val key = prefs().getString("gkey", "") ?: ""
        if (key.isEmpty()) {
            show("Mujhe AI brain ki key chahiye. Settings mein jaake key paste karo.")
            return
        }
        avatar.setMood(2)
        status.text = "Soch rahi hoon..."
        HinaBrain.ask(
            key, userName, mode, text,
            { reply -> runOnUiThread { show(reply) } },
            { err ->
                runOnUiThread {
                    show("Mera dimaag abhi busy hai, error " + err + ". Thodi der baad try karo.")
                }
            }
        )
    }

    override fun onResults(results: Bundle?) {
        retries = 0
        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = list?.firstOrNull()
        if (text.isNullOrBlank()) {
            avatar.setMood(0)
            status.text = "Ji, ek baar phir boliye..."
            if (continuousListening) scheduleListening(400L)
            return
        }
        process(text)
    }

    override fun onError(error: Int) {
        avatar.setMood(0)

        if (continuousListening) {
            // Khamoshi/no-match par bina baar-baar bole chupchaap naya session shuru karo.
            if (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                error == SpeechRecognizer.ERROR_NO_MATCH
            ) {
                status.text = "Ji, main sun rahi hoon. Boliye..."
                scheduleListening(400L)
                return
            }

            val now = System.currentTimeMillis()
            if (now - lastGentlePromptAt >= 12000L) {
                lastGentlePromptAt = now
                status.text = "Ji, ek baar phir boliye..."
                speak("Ji, ek baar phir boliye.")
            } else {
                status.text = "Mic dobara connect kar rahi hoon..."
                scheduleListening(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1000L else 700L)
            }
            return
        }

        // WhatsApp jaise multi-step flow mein limited retry rakho.
        if (state != 0) {
            if (retries < 2) {
                retries++
                status.text = "Ji, ek baar phir boliye..."
                scheduleListening(450L)
                return
            }
            resetFlow()
            listenAfter = false
            status.text = "Mic dabao ya type karke bhejo"
            speak("Koi baat nahi. Jab ready ho, dobara bol dena.")
            return
        }

        status.text = "Ji, ek baar phir boliye."
        avatar.say("Ji, ek baar phir boliye")
        speak("Ji, ek baar phir boliye.")
    }

    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onDestroy() {
        continuousListening = false
        listenAfter = false
        speechHandler.removeCallbacks(restartListeningTask)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        HinaVoice.stop()
        localTts?.stop()
        localTts?.shutdown()
        localTts = null
        super.onDestroy()
    }
}
