package nl.simon.schatkamertv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Kijkt op GitHub of er een nieuwere versie is en installeert die. */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/steincity1/schatkamer-tv/releases/latest"
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private var asked = false

    @Suppress("DEPRECATION")
    private fun currentVersion(a: Activity): Long {
        val info = a.packageManager.getPackageInfo(a.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    fun check(a: Activity, manual: Boolean = false) {
        if (asked && !manual) return
        asked = true
        Thread {
            try {
                val req = Request.Builder().url(RELEASES)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SchatkamerTV").build()
                val json = http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw IllegalStateException("GitHub ${r.code}")
                    JSONObject(r.body?.string() ?: "{}")
                }
                val tag = json.optString("tag_name")               // bv. v1.0.7
                val latest = tag.substringAfterLast('.').toLongOrNull() ?: return@Thread
                val assets = json.optJSONArray("assets")
                var url: String? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val o = assets.getJSONObject(i)
                    if (o.optString("name").endsWith(".apk")) url = o.optString("browser_download_url")
                }
                val mine = currentVersion(a)
                a.runOnUiThread {
                    if (a.isFinishing) return@runOnUiThread
                    if (latest > mine && url != null) {
                        AlertDialog.Builder(a)
                            .setTitle("Nieuwe versie beschikbaar")
                            .setMessage("Versie ${tag.removePrefix("v")} staat klaar (jij hebt 1.0.$mine). Nu bijwerken?")
                            .setPositiveButton("Bijwerken") { _, _ -> download(a, url) }
                            .setNegativeButton("Later", null)
                            .show()
                    } else if (manual) {
                        Toast.makeText(a, "Je hebt de nieuwste versie (1.0.$mine)", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (manual) a.runOnUiThread {
                    Toast.makeText(a, "Controleren mislukt: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun download(a: Activity, url: String) {
        Toast.makeText(a, "Nieuwe versie downloaden…", Toast.LENGTH_LONG).show()
        Thread {
            try {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                val file = File(dir, "SchatkamerTV.apk")
                http.newCall(Request.Builder().url(url).header("User-Agent", "SchatkamerTV").build())
                    .execute().use { r ->
                        if (!r.isSuccessful) throw IllegalStateException("download ${r.code}")
                        file.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
                    }
                a.runOnUiThread { install(a, file) }
            } catch (e: Exception) {
                a.runOnUiThread {
                    Toast.makeText(a, "Downloaden mislukt: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun install(a: Activity, file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, "Sta 'Onbekende apps installeren' toe voor Schatkamer TV en kies daarna opnieuw Bijwerken",
                Toast.LENGTH_LONG).show()
            try {
                a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${a.packageName}")))
            } catch (e: Exception) {
            }
            asked = false
            return
        }
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.updates", file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(i)
    }
}
