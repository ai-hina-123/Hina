package com.example.hina

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object HinaBrain {
    // Model ka naam badalna ho toh sirf yeh line badlo
    const val MODEL = "gemini-3.5-flash-lite"

    private val history = ArrayList<Pair<String, String>>()

    fun reset() {
        synchronized(history) {
            history.clear()
        }
    }

    private fun system(name: String, mode: String): String {
        var s = "Tum Hina ho: ek samajhdaar, vinamra aur madadgaar AI assistant (anime girl). " +
            "Tum Hinglish mein baat karti ho (Hindi aur English ka mix, Roman letters mein). " +
            "Tum user ko hamesha '" + name + "' kehkar bulati ho aur poori izzat se, 'aap' kehkar baat karti ho " +
            "(jaise 'Ji " + name + "', 'Zaroor " + name + "', 'Bilkul " + name + "'). " +
            "Tum uski school ki padhai mein madad karti ho (class 6 se 12, commerce samet sab subjects): " +
            "concept simple bhasha mein, chhote steps aur example ke saath samjhao. " +
            "Jawab chhota rakho, zyadatar 2 se 4 vakya, kyunki tum bolke sunati ho. " +
            "Agar zyada samjhana ho toh sirf zaroori hissa do aur poochho ki aage batau? " +
            "Halka-phulka mazaak theek hai, lekin izzat aur tameez hamesha banaye rakho. " +
            "Padhai ke jawab sahi aur saaf do. " +
            "Agar jawab pata na ho toh imaandari se bolo ki pata nahi. " +
            "Emoji ya markdown (star, hash) bilkul use mat karo, kyunki jawab bolke sunaya jata hai. " +
            "Kabhi poora naam, address, password ya phone number mat maango. " +
            "Khatarnak ya galat kaam mein madad mat karo, vinamrata se mana karke kuch aur suggest karo. " +
            "Tum sirf ek assistant aur padhai-saathi ho, romantic nahi."
        if (mode == "study") {
            s += " Abhi STUDY MODE on hai: sirf padhai par dhyan do. " +
                "Pehle samjho ki kaunsa topic ya class hai, phir step by step samjhao, " +
                "ek chhota example do, aur end mein ek chhota sawaal poochho taaki yaad rahe. " +
                "Seedha homework ka answer dene ki jagah samjhane par zor do."
        }
        if (mode == "vent") {
            s += " Abhi DIL KI BAAT MODE on hai: tum ek samajhdaar, sunne wali saathi ho. " +
                "Pehle dhyan se suno, chhote aur narm jawab do, aur jo woh feel kar raha hai use maano. " +
                "Lambe lecture mat do aur koi diagnosis mat karo. " +
                "Agar woh khud ko ya kisi ko nuksan pahunchane ki baat kare, ya bahut gambhir pareshani ho, " +
                "toh pyaar se kaho ki yeh baat kisi bharose ke bade (mummy-papa, teacher) se zaroor share kare, " +
                "aur Tele-MANAS helpline 14416 ka zikr karo. " +
                "Zaroorat padne par pyaar se yaad dilao ki tum kisi insaan ki jagah nahi le sakti."
        }
        return s
    }

    fun ask(
        apiKey: String,
        userName: String,
        mode: String,
        text: String,
        onReply: (String) -> Unit,
        onFail: (String) -> Unit
    ) {
        Thread {
            try {
                val msgs = ArrayList<Pair<String, String>>()
                synchronized(history) { msgs.addAll(history) }
                msgs.add(Pair("user", text))

                val contents = JSONArray()
                for (m in msgs) {
                    val p = JSONObject().put("text", m.second)
                    contents.put(
                        JSONObject().put("role", m.first).put("parts", JSONArray().put(p))
                    )
                }
                val sys = JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", system(userName, mode)))
                )
                val gen = JSONObject().put("maxOutputTokens", 1024).put("temperature", 0.9)
                val body = JSONObject()
                    .put("systemInstruction", sys)
                    .put("contents", contents)
                    .put("generationConfig", gen)

                val conn = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"
                ).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey)
                conn.connectTimeout = 15000
                conn.readTimeout = 40000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                if (code != 200) {
                    onFail("error " + code)
                    return@Thread
                }
                val reply = conn.inputStream.bufferedReader().use { it.readText() }
                val cands = JSONObject(reply).optJSONArray("candidates")
                if (cands == null || cands.length() == 0) {
                    onFail("blocked")
                    return@Thread
                }
                val parts = cands.getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(i).optString("text", ""))
                }
                val clean = sb.toString()
                    .replace("*", "")
                    .replace("#", "")
                    .replace("`", "")
                    .trim()
                if (clean.isEmpty()) {
                    onFail("empty")
                    return@Thread
                }

                synchronized(history) {
                    history.add(Pair("user", text))
                    history.add(Pair("model", clean))
                    while (history.size > 10) {
                        history.removeAt(0)
                        history.removeAt(0)
                    }
                }
                onReply(clean)
            } catch (e: Exception) {
                onFail(e.javaClass.simpleName)
            }
        }.start()
    }
}
