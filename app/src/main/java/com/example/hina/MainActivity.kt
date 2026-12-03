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
    private var tts: TextToSpeech? = null
    private lateinit var micButton: Button

    // Mic ek tap par continuous mode mein rahega, jab tak user Stop na kahe.
    @Volatile
    private var continuousListening = false
    private var recognitionRunning = false
    private var activityInForeground = false
    private var lastNoMatchNoticeAt = 0L
    private val listenHandler = Handler(Looper.getMainLooper())
    private val listenRestartRunnable = Runnable {
        if (continuousListening && activityInForeground && !isFinishing) {
            beginListeningRequest()
        }
    }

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

        micButton = makeButton("🎙️")
        micButton.setPadding(0, 0, 0, 0)
        micButton.background = roundBg("#0097A7", "#00E5FF", 28)
        micButton.setOnClickListener { toggleListening() }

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
        bar.addView(micButton, lpMic)

        root.addView(header)
        root.addView(mainArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(settingsArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bar)
        setContentView(root)
        updateMicButtonState()

        updateHeader()
        avatar.happy()
        avatar.say("Hello! Main Hina hoon")

        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("hi", "IN"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.US)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            if (listenAfter) {
                                listenAfter = false
                                continuousListening = true
                                updateMicButtonState()
                            }
                            if (continuousListening) scheduleListeningRestart(600)
                        }
                    }
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            avatar.setMood(0)
                            if (listenAfter) {
                                listenAfter = false
                                continuousListening = true
                                updateMicButtonState()
                            }
                            if (continuousListening) scheduleListeningRestart(450)
                        }
                    }
                })
            }
        }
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

    private fun toggleListening() {
        if (continuousListening) {
            stopListening(true)
        } else {
            startListening()
        }
    }

    private fun updateMicButtonState() {
        if (!::micButton.isInitialized) return
        if (continuousListening) {
            micButton.text = "⏹️"
            micButton.background = roundBg("#8E2430", "#FF6B78", 28)
            micButton.contentDescription = "Stop listening"
        } else {
            micButton.text = "🎙️"
            micButton.background = roundBg("#0097A7", "#00E5FF", 28)
            micButton.contentDescription = "Start listening"
        }
    }

    private fun startListening() {
        continuousListening = true
        updateMicButtonState()

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.text = "Mic permission allow karo"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            continuousListening = false
            updateMicButtonState()
            status.text = "Is phone mein speech recognition nahi mila"
            return
        }

        status.text = "Mic on hai. Bolo; rokne ke liye 'Stop Hina' kaho."
        scheduleListeningRestart(150)
    }

    private fun stopListening(speakConfirmation: Boolean) {
        continuousListening = false
        listenAfter = false
        listenHandler.removeCallbacks(listenRestartRunnable)
        if (recognitionRunning) {
            recognitionRunning = false
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
                // Recognition pehle hi band ho chuki ho toh kuch karna nahi.
            }
        }
        updateMicButtonState()
        avatar.setMood(0)
        status.text = "Mic band hai. Dobara shuru karne ke liye mic dabao."
        if (speakConfirmation) speak("Theek hai, mic band kar diya.")
    }

    private fun scheduleListeningRestart(delayMs: Long) {
        listenHandler.removeCallbacks(listenRestartRunnable)
        if (continuousListening && activityInForeground && !isFinishing) {
            listenHandler.postDelayed(listenRestartRunnable, delayMs)
        }
    }

    private fun beginListeningRequest() {
        if (!continuousListening || !activityInForeground || isFinishing || recognitionRunning) return

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            continuousListening = false
            updateMicButtonState()
            status.text = "Mic permission chahiye"
            return
        }

        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                continuousListening = false
                updateMicButtonState()
                status.text = "Is phone mein speech recognition nahi mila"
                return
            }
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                recognizer?.setRecognitionListener(this)
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            // Contact ka naam English spelling mein sunne ke liye.
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (state == 1) "en-IN" else "hi-IN")
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

            recognitionRunning = true
            recognizer?.startListening(intent)
            avatar.setMood(1)
            status.text = "Sun rahi hoon... (Stop: 'Stop Hina')"
        } catch (_: Exception) {
            recognitionRunning = false
            status.text = "Mic dobara connect kar rahi hoon..."
            scheduleListeningRestart(1000)
        }
    }

    private fun isStopListeningCommand(text: String): Boolean {
        val spoken = text.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        val stopPhrases = setOf(
            "stop", "stop hina", "hina stop", "stop listening", "stop mic",
            "ruko", "ruko hina", "hina ruko", "bas hina", "hina bas",
            "mic band", "mic band karo", "listen band karo",
            "रुको", "रुको हिना", "हिना रुको", "बस हिना", "हिना बस",
            "माइक बंद", "माइक बंद करो", "सुनना बंद करो", "रुक जाओ"
        )
        return spoken in stopPhrases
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
        if (requestCode == 1) {
            if (granted) {
                status.text = "Mic on hai. Bolo; rokne ke liye 'Stop Hina' kaho."
                scheduleListeningRestart(150)
            } else {
                continuousListening = false
                updateMicButtonState()
                status.text = "Mic ki permission chahiye"
            }
        }
    }

    private fun speak(text: String) {
        avatar.setMood(3)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hina")
    }

    private fun show(reply: String) {
        replyView.text = reply
        avatar.say(reply)
        status.text = if (continuousListening) "Jawab de rahi hoon..." else "Mic dabao ya type karke bhejo"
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

    private fun process(text: String) {
        subtitle.text = "YOU: " + text
        if (isStopListeningCommand(text)) {
            stopListening(false)
            show("Theek hai, main ruk gayi. Dobara baat karne ke liye mic dabao.")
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
        recognitionRunning = false
        retries = 0
        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = list?.firstOrNull()
        if (text.isNullOrEmpty()) {
            avatar.setMood(0)
            status.text = "Ji, ek baar phir boliye..."
            scheduleListeningRestart(550)
            return
        }
        process(text)
    }

    override fun onError(error: Int) {
        recognitionRunning = false
        avatar.setMood(0)

        // Continuous mode mein timeout/no-match par baar-baar bolkar pareshan nahi karegi.
        if (!continuousListening) {
            if (error != SpeechRecognizer.ERROR_CLIENT) {
                status.text = "Mic band hai. Dobara shuru karne ke liye mic dabao."
            }
            return
        }

        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            continuousListening = false
            updateMicButtonState()
            status.text = "Mic permission chahiye"
            return
        }

        val now = System.currentTimeMillis()
        if (error == SpeechRecognizer.ERROR_NO_MATCH ||
            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        ) {
            status.text = "Ji, ek baar phir boliye..."
            // Screen status update hoga; silence par voice prompt repeat nahi hoga.
            lastNoMatchNoticeAt = now
        } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
            status.text = "Mic ko ready kar rahi hoon..."
        } else {
            status.text = "Awaaz clear nahi mili. Ek baar phir boliye..."
        }

        scheduleListeningRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1100 else 650)
    }

    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onResume() {
        super.onResume()
        activityInForeground = true
        if (continuousListening) scheduleListeningRestart(350)
    }

    override fun onPause() {
        activityInForeground = false
        listenHandler.removeCallbacks(listenRestartRunnable)
        if (recognitionRunning) {
            recognitionRunning = false
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
                // Activity pause hone par recognizer already idle ho sakta hai.
            }
        }
        super.onPause()
    }

    override fun onDestroy() {
        continuousListening = false
        listenHandler.removeCallbacksAndMessages(null)
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
            // Activity close hone par recognizer cleanup best-effort hai.
        }
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
