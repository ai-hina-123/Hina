VoiceHelper.applySaved(this, tts)
val voiceBtn = makeButton("🔊 Hina ki awaaz")
        voiceBtn.setOnClickListener { VoiceHelper.showMenu(this, tts) }
        val lpv = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lpv.topMargin = dp(16)
        col.addView(voiceBtn, lpv)
