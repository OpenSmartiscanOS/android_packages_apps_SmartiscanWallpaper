package org.smartiscan.wallpaper

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import org.smartiscan.sdk.SmartiscanSdk
import org.smartiscan.sdk.theme.ThemeManager

/** wallpapers.db (A11 WallpaperDbHelper, same table), in device protected storage so the lock screen can read it before unlock. */
class Db(ctx: Context) : SQLiteOpenHelper(ctx, "wallpapers.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE wallpapers (_id INTEGER PRIMARY KEY AUTOINCREMENT, wallpaper_uri TEXT NOT NULL, " +
                "wallpaper_type INTEGER NOT NULL, setting_time INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}
}

class Row(val id: Long, val uri: String, val type: Int, val time: Long)

/** The history table, the stored image files and the small state (current lock / desktop wallpaper). */
object Store {
    @Volatile private var dbInst: SQLiteDatabase? = null

    fun dpCtx(ctx: Context): Context = (ctx.applicationContext ?: ctx).createDeviceProtectedStorageContext()

    fun db(ctx: Context): SQLiteDatabase {
        dbInst?.let { return it }
        synchronized(this) {
            dbInst?.let { return it }
            return Db(dpCtx(ctx)).writableDatabase.also { dbInst = it }
        }
    }

    fun filesDir(ctx: Context): File = File(dpCtx(ctx).filesDir, "wp").apply { mkdirs() }

    fun prefs(ctx: Context) = dpCtx(ctx).getSharedPreferences("state", Context.MODE_PRIVATE)

    fun notifyChanged(ctx: Context) = ctx.contentResolver.notifyChange(C.TABLE, null)

    // --- current wallpapers (what this app, or an app reported by system_server, set last) ---
    fun currentLock(ctx: Context): String? = prefs(ctx).getString("cur_lock", null)
    fun currentDesktop(ctx: Context): String? = prefs(ctx).getString("cur_desktop", null)
    fun setCurrentLock(ctx: Context, uri: String) = prefs(ctx).edit().putString("cur_lock", uri).apply()
    fun setCurrentDesktop(ctx: Context, uri: String) = prefs(ctx).edit().putString("cur_desktop", uri).apply()

    // --- rows ---

    /** Same uri and type: only refresh the time (A11 putToHistoryWallpapers), else insert. Returns the row id. */
    @Synchronized
    fun put(ctx: Context, uri: String, type: Int, time: Long = System.currentTimeMillis()): Long {
        val db = db(ctx)
        val id = db.rawQuery("SELECT _id FROM wallpapers WHERE wallpaper_uri=? AND wallpaper_type=?", arrayOf(uri, type.toString())).use {
            if (it.moveToFirst()) it.getLong(0) else -1L
        }
        val cv = ContentValues()
        cv.put("setting_time", time)
        val out = if (id >= 0) {
            db.update("wallpapers", cv, "_id=?", arrayOf(id.toString()))
            id
        } else {
            cv.put("wallpaper_uri", uri)
            cv.put("wallpaper_type", type)
            db.insert("wallpapers", null, cv)
        }
        notifyChanged(ctx)
        return out
    }

    /** Distinct uris of the given types, newest setting time first, only the ones that can still be opened. */
    fun history(ctx: Context, types: String = "1,2"): List<String> {
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        db(ctx).rawQuery(
            "SELECT wallpaper_uri, MAX(setting_time) m FROM wallpapers WHERE wallpaper_type IN ($types) GROUP BY wallpaper_uri ORDER BY m DESC",
            null,
        ).use {
            val present = themeKeys(ctx)
            while (it.moveToNext()) {
                val u = it.getString(0)
                if (resolvable(ctx, u, present) && seen.add(u)) out.add(u)
            }
        }
        return out
    }

    /** The auto-change list (A11 KeyguardViewPager): types 1, 2, 4, distinct uri, _id DESC, at most 25. */
    fun autoList(ctx: Context): List<String> {
        val out = ArrayList<String>()
        db(ctx).rawQuery(
            "SELECT wallpaper_uri, MAX(_id) m FROM wallpapers WHERE wallpaper_type IN (1,2,4) GROUP BY wallpaper_uri ORDER BY m DESC",
            null,
        ).use {
            val present = themeKeys(ctx)
            while (it.moveToNext() && out.size < C.MAX_LIST) {
                val u = it.getString(0)
                if (resolvable(ctx, u, present)) out.add(u)
            }
        }
        return out
    }

    @Synchronized
    fun deleteUri(ctx: Context, uri: String) {
        db(ctx).delete("wallpapers", "wallpaper_uri=?", arrayOf(uri))
        fileOfUri(ctx, uri)?.delete()
        if (currentLock(ctx) == uri) prefs(ctx).edit().remove("cur_lock").apply()
        if (currentDesktop(ctx) == uri) prefs(ctx).edit().remove("cur_desktop").apply()
        notifyChanged(ctx)
    }

    // --- files ---

    /** content://org.smartiscan.wallpaper/file/<id> -> the stored file, or null for other uris. */
    fun fileOfUri(ctx: Context, uri: String): File? {
        if (!uri.startsWith(C.FILE_PREFIX)) return null
        val id = uri.substring(C.FILE_PREFIX.length).toLongOrNull() ?: return null
        return File(filesDir(ctx), id.toString())
    }

    /** Stores an image written by [writer] and inserts a history row of [type]; returns its file uri. */
    @Synchronized
    fun newFile(ctx: Context, type: Int, writer: (OutputStream) -> Unit): String? {
        val dir = filesDir(ctx)
        val tmp = File(dir, "tmp_${System.nanoTime()}")
        val db = db(ctx)
        try {
            tmp.outputStream().use(writer)
            if (tmp.length() == 0L) return null
            db.beginTransaction()
            try {
                val cv = ContentValues()
                cv.put("wallpaper_uri", "pending")
                cv.put("wallpaper_type", type)
                cv.put("setting_time", System.currentTimeMillis())
                val id = db.insert("wallpapers", null, cv)
                if (id < 0 || !tmp.renameTo(File(dir, id.toString()))) return null
                val uri = C.FILE_PREFIX + id
                val u = ContentValues()
                u.put("wallpaper_uri", uri)
                db.update("wallpapers", u, "_id=?", arrayOf(id.toString()))
                db.setTransactionSuccessful()
                return uri
            } finally {
                db.endTransaction()
                notifyChanged(ctx)
            }
        } catch (e: Exception) {
            return null
        } finally {
            tmp.delete()
        }
    }

    // --- resolving uris ---

    fun themeKeys(ctx: Context): Set<String> = try {
        if (SmartiscanSdk.SDK_INT >= 7) ThemeManager.from(ctx).getWallpaperKeys("wallpaper.").toHashSet() else emptySet()
    } catch (e: Throwable) {
        emptySet()
    }

    fun themeKeyOf(uri: String): String? =
        if (uri.startsWith(C.THEME_SCHEME + "://")) uri.substring(C.THEME_SCHEME.length + 3) else null

    private fun resolvable(ctx: Context, uri: String, present: Set<String>): Boolean {
        themeKeyOf(uri)?.let { return it in present }
        fileOfUri(ctx, uri)?.let { return it.exists() }
        return false
    }

    /** Bytes of the image behind a history uri (theme wallpaper or stored file), or null. */
    fun open(ctx: Context, uri: String): InputStream? {
        themeKeyOf(uri)?.let { return ThemeManager.from(ctx).openWallpaper(it) }
        fileOfUri(ctx, uri)?.let { f -> return if (f.exists()) f.inputStream() else null }
        if (uri.startsWith("file:")) {
            val p = Uri.parse(uri).path ?: return null
            // temporary crop results in our own cache dir only
            val f = File(p)
            return if (f.canonicalPath.startsWith(ctx.cacheDir.canonicalPath)) f.inputStream() else null
        }
        return null
    }
}
