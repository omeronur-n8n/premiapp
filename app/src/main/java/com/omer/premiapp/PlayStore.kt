package com.omer.premiapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.text.Html
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class AppHit(
    val name: String,
    val pkg: String,
    val iconUrl: String?,
    val installed: Boolean = false,
)

/**
 * Google Play'in herkese açık sayfalarından uygulama adı ve logo adresini çeker.
 * Resmî bir API olmadığı için sayfa yapısı değişirse arama boş dönebilir;
 * bu durumda yüklü uygulamalar ve elle giriş yine çalışır.
 */
object PlayStore {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
        c.connectTimeout = 8000
        c.readTimeout = 10000
        return try {
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun meta(html: String, prop: String): String? {
        val a = Regex("""<meta[^>]+property="$prop"[^>]+content="([^"]+)"""").find(html)
        val b = Regex("""<meta[^>]+content="([^"]+)"[^>]+property="$prop"""").find(html)
        return (a ?: b)?.groupValues?.get(1)
    }

    private fun decode(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()

    /** Play logosunu 256 px kare olarak iste. */
    private fun sized(url: String) = url.substringBefore('=') + "=s256"

    suspend fun search(query: String): List<AppHit> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val html = runCatching { get("https://play.google.com/store/search?q=$q&c=apps&hl=tr&gl=TR") }
            .getOrNull() ?: return@withContext emptyList()
        val pkgs = Regex("""/store/apps/details\?id=([A-Za-z0-9_.]+)""")
            .findAll(html).map { it.groupValues[1] }.distinct().take(6).toList()
        coroutineScope { pkgs.map { async { details(it) } }.awaitAll().filterNotNull() }
    }

    suspend fun details(pkg: String): AppHit? = withContext(Dispatchers.IO) {
        runCatching {
            val html = get("https://play.google.com/store/apps/details?id=$pkg&hl=tr&gl=TR")
            val title = meta(html, "og:title")?.let(::decode)
                ?.substringBefore(" - Google Play")
                ?.substringBefore(" – Google Play")
                ?.substringBefore(" - Apps on Google Play")
                ?.substringBefore(" - Google Play'de Uygulamalar")
                ?.trim()
            val icon = meta(html, "og:image")?.let(::decode)?.let(::sized)
            AppHit(title?.takeIf { it.isNotBlank() } ?: pkg, pkg, icon)
        }.getOrNull()
    }
}

object Installed {
    @Volatile private var cache: List<AppHit>? = null

    @Suppress("DEPRECATION")
    fun all(ctx: Context): List<AppHit> = cache ?: run {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { AppHit(it.loadLabel(pm).toString(), it.activityInfo.packageName, null, installed = true) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.name.lowercase(TR) }
            .also { cache = it }
    }

    fun search(ctx: Context, q: String): List<AppHit> {
        val query = q.trim().lowercase(TR)
        if (query.isEmpty()) return emptyList()
        return all(ctx).filter { it.name.lowercase(TR).contains(query) }.take(5)
    }

    fun icon(ctx: Context, pkg: String?): Bitmap? {
        if (pkg == null) return null
        return try {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(160, 160)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } catch (e: Exception) {
            null
        }
    }
}

/** Logodan iki baskın renk: kartın ve arka planın gradyanı bunlardan oluşur. */
object LogoColors {
    suspend fun extract(ctx: Context, iconUrl: String?, pkg: String?): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            val bmp: Bitmap? = iconUrl?.let { url ->
                val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).size(160).build()
                val res = ctx.imageLoader.execute(req)
                ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            } ?: Installed.icon(ctx, pkg)
            if (bmp == null) return@withContext Sub.DEFAULT_C1 to Sub.DEFAULT_C2
            val p = Palette.from(bmp).maximumColorCount(16).generate()
            val swatches = listOfNotNull(
                p.vibrantSwatch, p.lightVibrantSwatch, p.darkVibrantSwatch,
                p.mutedSwatch, p.darkMutedSwatch, p.dominantSwatch
            ).map { it.rgb }.filter { !nearGray(it) }.distinct()
            when {
                swatches.size >= 2 -> swatches[0] to swatches[1]
                swatches.size == 1 -> swatches[0] to darken(swatches[0])
                else -> Sub.DEFAULT_C1 to Sub.DEFAULT_C2
            }
        }

    /** Beyaz/siyah/gri tonları (logo arka planları) gradyana alma. */
    private fun nearGray(c: Int): Boolean {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        return (max - min) < 28
    }

    private fun darken(c: Int): Int {
        val r = ((c shr 16) and 0xFF) * 55 / 100
        val g = ((c shr 8) and 0xFF) * 55 / 100
        val b = (c and 0xFF) * 55 / 100
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
