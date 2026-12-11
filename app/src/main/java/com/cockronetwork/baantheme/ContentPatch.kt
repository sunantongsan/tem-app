package com.cockronetwork.baantheme

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Loads saved patch themes as soon as the app (or a widget) starts. */
class BaanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        ContentPatch.loadSaved(this)
        // check for new themes once a day even if the app is never opened
        PatchJob.schedule(this)
    }
}

/**
 * Keeps the last crash (and caught problems) in a file so the next start can show it and the
 * user can send it to the developer — there is no way to see a phone's crash log otherwise.
 */
object CrashLog {
    private fun file(c: Context) = File(c.filesDir, "crash.txt")

    fun install(c: Context) {
        val app = c.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            record(app, "CRASH", e)
            try { HomeSafety.onCrash(app) } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
    }

    fun record(c: Context, what: String, e: Throwable) {
        try {
            val sw = java.io.StringWriter()
            e.printStackTrace(java.io.PrintWriter(sw))
            val head = "[$what] ${java.util.Date()} · app ${appVersion(c)} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})\n"
            val f = file(c)
            val old = if (f.exists()) f.readText().takeLast(6000) else ""
            f.writeText(old + head + sw.toString().take(6000) + "\n\n")
        } catch (_: Throwable) {}
    }

    private fun appVersion(c: Context) = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName
    } catch (e: Exception) { "?" }

    fun take(c: Context): String? {
        val f = file(c)
        if (!f.exists()) return null
        val s = f.readText(); f.delete()
        return s.ifBlank { null }
    }
}

/**
 * Content patch: new themes and new pictures without a new app build.
 *
 * The app reads content/themes.json from the GitHub repo, downloads the pictures it lists
 * into the phone once, and keeps them. Push new pictures + edit themes.json → every phone
 * gets them the next time the app is opened. See content/README.md.
 */
object ContentPatch {
    private val BASES = listOf(
        "https://raw.githubusercontent.com/sunantongsan/tem-app/main/content/",
        "https://cdn.jsdelivr.net/gh/sunantongsan/tem-app@main/content/",
    )
    private const val MANIFEST = "themes.json"
    private const val MIN_GAP_MS = 10 * 60_000L

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var lastSync = 0L

    private fun dir(c: Context) = File(c.filesDir, "content").apply { mkdirs() }

    /** themes already downloaded earlier (no internet needed) */
    fun loadSaved(c: Context) {
        val f = File(dir(c), MANIFEST)
        if (!f.exists()) return
        try {
            Themes.patch = parse(c, JSONObject(f.readText()), requireFiles = true)
        } catch (_: Exception) {}
    }

    /**
     * Fetch the latest manifest + any new pictures in the background.
     * [onChanged] runs on the main thread only when the theme list changed.
     */
    fun sync(c: Context, force: Boolean = false, onChanged: () -> Unit = {}) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSync < MIN_GAP_MS) return
        lastSync = now
        val app = c.applicationContext
        io.execute {
            if (syncNow(app)) main.post(onChanged)
        }
    }

    /**
     * Fetch the manifest and any new pictures right now, on the calling (background) thread.
     * Used by [sync] and by the daily background check ([PatchJob]).
     * Returns true when the theme list changed.
     */
    @Synchronized
    fun syncNow(c: Context): Boolean {
        val app = c.applicationContext
        try {
            val (base, text) = fetchManifest() ?: return false
            val json = JSONObject(text)
            val themes = json.optJSONArray("themes") ?: return false
            // download pictures that this phone doesn't have yet
            // (one broken picture must not stop the others)
            for (i in 0 until themes.length()) {
                val t = themes.getJSONObject(i)
                if (!fitsThisApp(app, t)) continue
                for (group in listOf("images", "icons")) {
                    val imgs = t.optJSONObject(group) ?: continue
                    for (key in imgs.keys()) {
                        val path = imgs.getString(key)
                        val local = localFile(app, path)
                        if (local.length() > 0) continue
                        try { download(base + path, local) } catch (_: Exception) {}
                    }
                }
            }
            val before = Themes.patch
            val after = parse(app, json, requireFiles = true)
            File(dir(app), MANIFEST).writeText(text)
            Themes.patch = after
            if (before != after) {
                // redraw placed widgets whose theme just changed or arrived
                WidgetRenderer.allIds(app).forEach { (id, kind) ->
                    try { WidgetRenderer.update(app, id, kind) } catch (_: Exception) {}
                }
                return true
            }
        } catch (_: Exception) {}
        return false
    }

    private fun fetchManifest(): Pair<String, String>? {
        for (base in BASES) {
            try {
                val text = get(base + MANIFEST + "?t=" + System.currentTimeMillis() / 60_000)
                    .toString(Charsets.UTF_8)
                if (text.trim().startsWith("{")) return base to text
            } catch (_: Exception) {}
        }
        return null
    }

    private fun get(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(url: String, to: File) {
        to.parentFile?.mkdirs()
        val tmp = File(to.path + ".part")
        tmp.writeBytes(get(url))
        if (!tmp.renameTo(to)) tmp.delete()
    }

    /** a new picture must have a new file name (e.g. wall_v2.webp) so phones download it again */
    private fun localFile(c: Context, path: String) = File(dir(c), path.replace("..", "_"))

    private fun fitsThisApp(c: Context, t: JSONObject): Boolean {
        val code = try {
            @Suppress("DEPRECATION")
            c.packageManager.getPackageInfo(c.packageName, 0).versionCode
        } catch (e: Exception) { Int.MAX_VALUE }
        return t.optInt("minApp", 0) <= code && !t.optBoolean("hidden", false)
    }

    private fun parse(c: Context, json: JSONObject, requireFiles: Boolean): List<AppTheme> {
        val arr = json.optJSONArray("themes") ?: return emptyList()
        val out = ArrayList<AppTheme>()
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            if (!fitsThisApp(c, t)) continue
            val id = t.optString("id").takeIf { it.isNotBlank() } ?: continue
            val base = Themes.builtIns.firstOrNull { it.id == id }
            val imgs = t.optJSONObject("images") ?: JSONObject()

            // a picture listed in the patch wins; otherwise keep the built-in one (when patching a built-in theme)
            fun img(key: String, fallbackKey: String? = null): Img? {
                val path = imgs.optString(key).ifBlank { fallbackKey?.let { imgs.optString(it) }.orEmpty() }
                if (path.isNotBlank()) {
                    val f = localFile(c, path)
                    return if (f.length() > 0) Img.File(f.path) else null
                }
                return null
            }

            fun color(key: String, def: Int?): Int? =
                t.optString(key).takeIf { it.isNotBlank() }?.let { runCatching { Color.parseColor(it) }.getOrNull() } ?: def

            val wall = img("wall") ?: base?.wall
            if (wall == null) continue // a new theme needs at least its wallpaper
            if (requireFiles && imgs.has("wall") && img("wall") == null) continue // not downloaded yet
            val thumb = img("thumb", "wall") ?: base?.thumb ?: wall
            val theme = AppTheme(
                id = id,
                name = t.optString("name").ifBlank { base?.name ?: id },
                desc = t.optString("desc").ifBlank { base?.desc.orEmpty() },
                fontKey = t.optString("font").ifBlank { base?.fontKey ?: "itim" },
                wall = wall,
                thumb = thumb,
                banner = img("banner", "wall") ?: base?.banner ?: wall,
                motif = img("motif") ?: base?.motif ?: thumb,
                iconPlate = img("plate") ?: base?.iconPlate ?: Img.Res(R.drawable.plate_duck),
                almanac = img("almanac", "wall") ?: base?.almanac ?: wall,
                vignette = img("vignette", "wall") ?: base?.vignette ?: wall,
                scene = img("scene", "wall") ?: base?.scene ?: wall,
                ink = color("ink", base?.ink) ?: Color.WHITE,
                calendarInk = color("calendarInk", base?.calendarInk) ?: Color.WHITE,
                panel = color("panel", base?.panel) ?: Color.parseColor("#2B2340"),
                accent = color("accent", base?.accent) ?: Color.parseColor("#FFD977"),
                iconInk = color("iconInk", base?.iconInk) ?: Color.WHITE,
                panelInk = color("panelInk", base?.panelInk) ?: Color.WHITE,
                seedColor = color("seed", base?.seedColor),
                widgetBg = base?.widgetBg,
                fromPatch = base == null,
                icons = t.optJSONObject("icons")?.let { ic ->
                    ic.keys().asSequence().mapNotNull { pkg ->
                        val f = localFile(c, ic.optString(pkg))
                        if (ic.optString(pkg).isNotBlank() && f.length() > 0) pkg to (Img.File(f.path) as Img) else null
                    }.toMap()
                } ?: emptyMap(),
            )
            out.add(theme)
        }
        return out
    }
}
