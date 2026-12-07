package com.alwan.accessbubble

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/** زر التحديث: يشوف آخر نسخة بـ GitHub Releases وينزلها ويثبتها */
object Updater {

    private const val API = "https://api.github.com/repos/p2p37mx/snooker-bubble/releases?per_page=30"
    private const val PREFIX = "access-"

    fun currentVersion(ctx: Context): Long {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    fun check(a: Activity) {
        val main = Handler(Looper.getMainLooper())
        Toast.makeText(a, "ديدوّر على تحديث…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val c = URL(API).openConnection() as HttpURLConnection
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "AccessBubble")
                c.connectTimeout = 15000
                c.readTimeout = 15000
                val body = c.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                var bestN = -1L
                var bestUrl: String? = null
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val tag = r.optString("tag_name")
                    if (!tag.startsWith(PREFIX)) continue
                    val n = tag.removePrefix(PREFIX).toLongOrNull() ?: continue
                    val assets = r.optJSONArray("assets") ?: continue
                    for (j in 0 until assets.length()) {
                        val u = assets.getJSONObject(j).optString("browser_download_url")
                        if (u.endsWith(".apk") && n > bestN) { bestN = n; bestUrl = u }
                    }
                }
                val cur = currentVersion(a)
                main.post {
                    if (a.isFinishing) return@post
                    if (bestUrl == null || bestN <= cur) {
                        Toast.makeText(a, "عندك آخر نسخة ✅ (رقم $cur)", Toast.LENGTH_LONG).show()
                    } else {
                        AlertDialog.Builder(a)
                            .setTitle("أكو تحديث جديد 🎉")
                            .setMessage("نسختك: $cur\nالجديدة: $bestN\n\nتريد تنزلها هسه؟")
                            .setPositiveButton("نزّل وثبّت") { _, _ -> download(a, bestUrl!!, bestN) }
                            .setNegativeButton("بعدين", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                main.post {
                    Toast.makeText(a, "ما گدرت أتصل، تأكد من الإنترنت", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun download(a: Activity, url: String, n: Long) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, "فعّل «السماح من هذا المصدر» وارجع اضغط تحديث مرة ثانية", Toast.LENGTH_LONG).show()
            a.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))
            )
            return
        }
        val dm = a.getSystemService(DownloadManager::class.java)
        val name = "AccessBubble-$n.apk"
        a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { java.io.File(it, name).delete() }
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("تحديث فقاعة الوصول")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS, name)
        val id = try { dm.enqueue(req) } catch (e: Exception) {
            a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return
        }
        Toast.makeText(a, "ديتنزّل… ⏬", Toast.LENGTH_SHORT).show()

        val app = a.applicationContext
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                try { app.unregisterReceiver(this) } catch (_: Exception) {}
                val uri = dm.getUriForDownloadedFile(id)
                if (uri == null) {
                    Toast.makeText(app, "فشل التنزيل، جرب مرة ثانية", Toast.LENGTH_LONG).show()
                    return
                }
                val inst = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                try { app.startActivity(inst) } catch (e: Exception) {
                    Toast.makeText(app, "افتح التحديث من الإشعارات", Toast.LENGTH_LONG).show()
                }
            }
        }
        val f = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(rx, f, Context.RECEIVER_EXPORTED)
        else app.registerReceiver(rx, f)
    }
}
