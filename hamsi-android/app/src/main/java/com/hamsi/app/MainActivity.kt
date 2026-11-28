package com.hamsi.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.*
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    // Hata verirse bu sayıyı 2048 veya 4096 yap (modelin bağlam boyutuyla aynı olmalı)
    private val MAX_TOKENS = 1024
    private val SYSTEM = "Sen Hamsi'sin, Türkçe konuşan kişisel yapay zeka asistanısın. " +
        "Kısa, net ve samimi cevap ver, kullanıcıya 'efendim' de."
    private val tr = Locale("tr", "TR")

    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private var tts: TextToSpeech? = null
    private var llm: LlmInference? = null
    private val gecmis = mutableListOf<Pair<String, String>>()
    private val modelDosyasi by lazy { File(filesDir, "model.task") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(40), dp(12), dp(12))
        }
        val modelBtn = Button(this).apply {
            text = "Model seç (.task)"
            setOnClickListener { modelSec() }
        }
        log = TextView(this).apply {
            textSize = 16f
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        scroll = ScrollView(this).apply { addView(log) }
        input = EditText(this).apply {
            hint = "Hamsi'ye yaz..."
            maxLines = 3
        }
        val mic = Button(this).apply {
            text = "🎤"
            setOnClickListener { dinle() }
        }
        val send = Button(this).apply {
            text = "Gönder"
            setOnClickListener { gonder(input.text.toString()) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(mic)
            addView(send)
        }
        root.addView(modelBtn)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(row)
        setContentView(root)

        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) tts?.language = tr
        }

        if (modelDosyasi.exists()) modelYukle()
        else yaz("Hamsi", "Önce 'Model seç' ile Gemma .task dosyasını seç efendim.")
    }

    private fun yaz(kim: String, metin: String) = runOnUiThread {
        log.append("$kim: $metin\n\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun konus(metin: String) {
        tts?.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "hamsi")
    }

    // ---------- Model ----------
    private fun modelSec() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }, 1)
    }

    private fun kopyala(uri: Uri) {
        yaz("Hamsi", "Model kopyalanıyor, birkaç dakika sürebilir...")
        Thread {
            try {
                contentResolver.openInputStream(uri)!!.use { i ->
                    modelDosyasi.outputStream().use { o -> i.copyTo(o) }
                }
                modelYukle()
            } catch (e: Throwable) {
                yaz("Hata", e.toString())
            }
        }.start()
    }

    private fun modelYukle() {
        yaz("Hamsi", "Model yükleniyor...")
        Thread {
            try {
                val opts = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelDosyasi.absolutePath)
                    .setMaxTokens(MAX_TOKENS)
                    .build()
                llm = LlmInference.createFromOptions(this@MainActivity, opts)
                yaz("Hamsi", "Hazırım efendim.")
                konus("Hazırım efendim.")
            } catch (e: Throwable) {
                yaz("Hata", e.toString())
            }
        }.start()
    }

    // ---------- Sohbet ----------
    private fun prompt(q: String): String {
        val sb = StringBuilder()
        sb.append("<start_of_turn>user\n$SYSTEM<end_of_turn>\n<start_of_turn>model\nTamam efendim.<end_of_turn>\n")
        for ((u, a) in gecmis) {
            sb.append("<start_of_turn>user\n$u<end_of_turn>\n<start_of_turn>model\n$a<end_of_turn>\n")
        }
        sb.append("<start_of_turn>user\n$q<end_of_turn>\n<start_of_turn>model\n")
        return sb.toString()
    }

    private fun gonder(metin: String) {
        val m = metin.trim()
        if (m.isEmpty()) return
        runOnUiThread { input.setText("") }
        yaz("Sen", m)
        if (komut(m)) return
        val model = llm
        if (model == null) {
            yaz("Hamsi", "Model henüz hazır değil efendim.")
            return
        }
        Thread {
            try {
                val cevap = model.generateResponse(prompt(m)).trim()
                gecmis.add(m to cevap)
                if (gecmis.size > 3) gecmis.removeAt(0)
                yaz("Hamsi", cevap)
                konus(cevap)
            } catch (e: Throwable) {
                yaz("Hata", e.toString())
            }
        }.start()
    }

    // ---------- Telefona erişim (model beklemeden çalışan komutlar) ----------
    private fun komut(m: String): Boolean {
        val k = m.lowercase(tr).trim().trimEnd('.', '!', '?')
        for (son in listOf(" aç", " başlat")) {
            if (k.endsWith(son)) {
                uygulamaAc(k.removeSuffix(son))
                return true
            }
        }
        if (k.startsWith("ara ")) {
            val no = k.removePrefix("ara ").filter { it.isDigit() || it == '+' }
            if (no.isNotEmpty()) {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$no")))
                yaz("Hamsi", "$no için arama ekranı açıldı.")
                return true
            }
        }
        if (k.contains("saat kaç")) {
            val s = "Saat " + SimpleDateFormat("HH:mm", tr).format(Date()) + " efendim."
            yaz("Hamsi", s)
            konus(s)
            return true
        }
        return false
    }

    private fun uygulamaAc(ad: String) {
        val adi = ad.removeSuffix(" uygulamasını").trim()
        if (adi.isEmpty()) return
        val pm = packageManager
        val bulunan = pm.getInstalledApplications(0).firstOrNull {
            pm.getApplicationLabel(it).toString().lowercase(tr).contains(adi) &&
                pm.getLaunchIntentForPackage(it.packageName) != null
        }
        if (bulunan == null) {
            yaz("Hamsi", "'$adi' diye bir uygulama bulamadım efendim.")
            return
        }
        pm.getLaunchIntentForPackage(bulunan.packageName)?.let { startActivity(it) }
        yaz("Hamsi", "${pm.getApplicationLabel(bulunan)} açılıyor.")
    }

    // ---------- Ses ----------
    private fun dinle() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        try {
            startActivityForResult(i, 2)
        } catch (e: ActivityNotFoundException) {
            yaz("Hata", "Telefonda ses tanıma uygulaması yok.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            1 -> data.data?.let { kopyala(it) }
            2 -> data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { gonder(it) }
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        llm?.close()
        super.onDestroy()
    }
}
