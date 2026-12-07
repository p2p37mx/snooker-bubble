package com.alwan.accessbubble

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer

/** يقرا الباركود / QR من صورة بالاستوديو */
class QrActivity : Activity() {

    private val reqPick = 21
    private val dp get() = resources.displayMetrics.density
    private lateinit var img: ImageView
    private lateinit var out: TextView
    private lateinit var actions: LinearLayout
    private var text: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "قراءة باركود من صورة"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            val p = (18 * dp).toInt()
            setPadding(p, p, p, p)
            setBackgroundColor(0xFFF3F4F6.toInt())
        }
        root.addView(TextView(this).apply {
            text = "📷 باركود من الاستوديو"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFF1E3A8A.toInt())
            gravity = Gravity.CENTER
        })
        root.addView(button("اختار صورة من الاستوديو", 0xFF2563EB.toInt()) { pick() }, lp(14))

        img = ImageView(this).apply {
            adjustViewBounds = true
            maxHeight = (260 * dp).toInt()
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(img, lp(14))

        out = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF111827.toInt())
            setTextIsSelectable(true)
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
            background = rounded(Color.WHITE)
            text = "اختار صورة بيها باركود أو QR."
        }
        root.addView(out, lp(14))

        actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(actions, lp(10))

        root.addView(TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF6B7280.toInt())
            setLineSpacing(0f, 1.3f)
            text = "تلميح: تگدر من الاستوديو تضغط «مشاركة» على الصورة وتختار «قراءة باركود من صورة» مباشرة."
        }, lp(16))

        setContentView(ScrollView(this).apply { addView(root) })

        val shared = sharedUri(intent)
        if (shared != null) handle(shared) else if (savedInstanceState == null) pick()
    }

    @Suppress("DEPRECATION")
    private fun sharedUri(i: Intent?): Uri? {
        if (i?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM)
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        try {
            startActivityForResult(Intent.createChooser(i, "اختار صورة الباركود"), reqPick)
        } catch (e: Exception) {
            Toast.makeText(this, "ما لگيت الاستوديو", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqPick && resultCode == RESULT_OK) data?.data?.let { handle(it) }
    }

    private fun handle(uri: Uri) {
        out.text = "ديقرا…"
        actions.removeAllViews()
        Thread {
            val bmp = load(uri)
            val res = bmp?.let { mlkit(it) ?: decode(it)?.let { r -> Pair(r.barcodeFormat.toString(), r.text) } }
            runOnUiThread {
                if (bmp != null) img.setImageBitmap(bmp)
                show(res)
            }
        }.start()
    }

    private fun load(uri: Uri): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / s > 2000) s *= 2
        contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
        }
    } catch (e: Exception) {
        null
    }

    /** قارئ Google (أقوى ويه الصور المصوّرة واللمعة والشعار بالنص) */
    private fun mlkit(b: Bitmap): Pair<String, String>? = try {
        val client = com.google.mlkit.vision.barcode.BarcodeScanning.getClient()
        val list = com.google.android.gms.tasks.Tasks.await(
            client.process(com.google.mlkit.vision.common.InputImage.fromBitmap(b, 0))
        )
        client.close()
        list.firstOrNull { !it.rawValue.isNullOrEmpty() }?.let { Pair("Google", it.rawValue!!) }
    } catch (e: Exception) {
        null
    }

    private fun decode(src: Bitmap): Result? {
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to BarcodeFormat.values().toList(),
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        val reader = MultiFormatReader().apply { setHints(hints) }
        // نجرب الحجم الأصلي وبعدين نصغّره (الصور الكبيرة أحياناً تفشل)
        var b = src
        repeat(3) {
            val w = b.width
            val h = b.height
            val px = IntArray(w * h)
            b.getPixels(px, 0, w, 0, 0, w, h)
            val lum = RGBLuminanceSource(w, h, px)
            for (bin in listOf(HybridBinarizer(lum), GlobalHistogramBinarizer(lum),
                HybridBinarizer(lum.invert()))) {
                try { return reader.decodeWithState(BinaryBitmap(bin)) } catch (_: Exception) {}
                reader.reset()
            }
            if (minOf(w, h) < 400) return null
            b = Bitmap.createScaledBitmap(b, w / 2, h / 2, true)
        }
        return null
    }

    private fun show(r: Pair<String, String>?) {
        actions.removeAllViews()
        if (r == null) {
            text = null
            out.text = "❌ ما گدرت ألگه باركود بهاي الصورة.\nجرب صورة أوضح، أو قصّ الصورة على الباركود بس."
            actions.addView(button("جرب صورة ثانية", 0xFF2563EB.toInt()) { pick() }, lp(0))
            return
        }
        val t = r.second
        text = t
        out.text = "✅ انقرا\n\n$t"
        zainCash(t)
        actions.addView(button("نسخ 📋", 0xFF16A34A.toInt()) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("qr", t))
            Toast.makeText(this, "انسخ ✔", Toast.LENGTH_SHORT).show()
        }, lp(0))
        val link = t.trim()
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(link) || link.startsWith("www.")) {
            actions.addView(button("فتح الرابط 🔗", 0xFF7C3AED.toInt()) {
                val u = if (link.startsWith("www.")) "https://$link" else link
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                catch (e: Exception) { Toast.makeText(this, "ماكو تطبيق يفتح هذا الرابط", Toast.LENGTH_SHORT).show() }
            }, lp(8))
        }
        actions.addView(button("مشاركة / إرسال لتطبيق ↗", 0xFF0EA5E9.toInt()) {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "إرسال"
            ))
        }, lp(8))
        actions.addView(button("صورة ثانية", 0xFF6B7280.toInt()) { pick() }, lp(8))
    }

    /** كود «التعبئة من خلال الوكيل» مال زين كاش: يطلع رقم الزبون والوقت الباقي */
    private fun zainCash(t: String) {
        val j = try { org.json.JSONObject(t.trim()) } catch (e: Exception) { return }
        val msisdn = j.optString("MSISDN")
        if (msisdn.isEmpty()) return
        val local = if (msisdn.startsWith("964")) "0" + msisdn.removePrefix("964") else msisdn
        val short = local.removePrefix("0") // لخانة +964 بتطبيق الوكيل
        val exp = j.optString("EXPIRY").toLongOrNull()
        val info = StringBuilder("💳 طلب تعبئة زين كاش\n\n📱 رقم الزبون: $local")
        if (exp != null) {
            val left = (exp - System.currentTimeMillis()) / 1000
            val at = java.text.SimpleDateFormat("hh:mm a", java.util.Locale("ar")).format(java.util.Date(exp))
            info.append(
                if (left > 0) "\n⏱️ باقي: ${left / 60} دقيقة و ${left % 60} ثانية (ينتهي $at)"
                else "\n⛔ الكود منتهي (انتهى $at) — اطلب من الزبون كود جديد"
            )
        }
        val ref = j.optString("TRANSACTIONREFERENCE")
        if (ref.isNotEmpty()) info.append("\n🔖 المرجع: $ref")
        out.text = info.toString()
        actions.addView(button("نسخ رقم الزبون 📋 ($short)", 0xFF7C3AED.toInt()) {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("رقم", short))
            Toast.makeText(this, "انسخ $short ✔ (بدون صفر، لخانة +964)", Toast.LENGTH_SHORT).show()
        }, 0, lp(0))
        actions.addView(button("فتح زين كاش للوكيل 🟦", 0xFF0891B2.toInt()) {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("رقم", short))
            openZainAgent(short)
        }, 1, lp(8))
    }

    /** يلگه تطبيق «زين كاش للوكيل» ويفتحه (والرقم بالحافظة جاهز للصق) */
    private fun findZainAgent(): String? {
        val pm = packageManager
        val apps = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        fun score(pkg: String, label: String): Int {
            val l = label.lowercase(); val p = pkg.lowercase()
            val zain = l.contains("زين كاش") || l.contains("zain cash") || l.contains("zaincash") || p.contains("zaincash")
            if (!zain) return 0
            val agent = l.contains("وكيل") || l.contains("للو") || l.contains("agent") || p.contains("agent")
            return if (agent) 2 else 1
        }
        return apps.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .maxByOrNull { score(it.first, it.second) }
            ?.takeIf { score(it.first, it.second) > 0 }?.first
    }

    private fun openZainAgent(number: String) {
        val pkg = findZainAgent()
        if (pkg == null) {
            Toast.makeText(this, "ما لگيت تطبيق زين كاش للوكيل", Toast.LENGTH_LONG).show()
            return
        }
        // إذا التطبيق يستقبل نص نرسله مباشرة، وإلا نفتحه بس
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, number).setPackage(pkg)
        val i = if (send.resolveActivity(packageManager) != null) send
                else packageManager.getLaunchIntentForPackage(pkg)
        try {
            startActivity(i)
            Toast.makeText(this, "الرقم $number منسوخ — الصقه بخانة الرقم", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "ما گدرت أفتحه", Toast.LENGTH_SHORT).show()
        }
    }

    private fun rounded(c: Int) = GradientDrawable().apply {
        setColor(c)
        cornerRadius = 16 * dp
    }

    private fun button(t: String, col: Int, f: () -> Unit) = Button(this).apply {
        text = t
        textSize = 16f
        setTextColor(Color.WHITE)
        isAllCaps = false
        background = rounded(col)
        setOnClickListener { f() }
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = (top * dp).toInt() }
}
