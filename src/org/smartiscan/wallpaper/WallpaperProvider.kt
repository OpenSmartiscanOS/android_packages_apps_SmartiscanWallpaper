package org.smartiscan.wallpaper

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * The wallpaper history (A11 WallpaperProvider): table `wallpapers`, `file/<id>` for stored images and
 * `call(next_lock_wallpaper)`. Read and write need org.smartiscan.permission.WALLPAPER_HISTORY.
 */
class WallpaperProvider : ContentProvider() {
    private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(C.AUTHORITY, "wallpapers", 1)
        addURI(C.AUTHORITY, "wallpapers/#", 2)
        addURI(C.AUTHORITY, "file/#", 3)
    }

    override fun onCreate(): Boolean {
        Seeder.start(context!!)
        return true
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        1 -> "vnd.android.cursor.dir/vnd.smartiscan.wallpapers"
        2 -> "vnd.android.cursor.item/vnd.smartiscan.wallpapers"
        else -> null
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sortOrder: String?): Cursor? {
        val ctx = context!!
        val (sel, a) = where(uri, selection, args) ?: return null
        return Store.db(ctx).query("wallpapers", projection, sel, a, null, null, sortOrder ?: "setting_time DESC")
            .also { it.setNotificationUri(ctx.contentResolver, C.TABLE) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        if (matcher.match(uri) != 1 || values == null) return null
        val v = ContentValues(values)
        if (!v.containsKey("setting_time")) v.put("setting_time", System.currentTimeMillis())
        if (v.getAsString("wallpaper_uri") == null || v.getAsInteger("wallpaper_type") == null) return null
        val id = Store.db(context!!).insert("wallpapers", null, v)
        if (id < 0) return null
        Store.notifyChanged(context!!)
        return ContentUris.withAppendedId(C.TABLE, id)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        if (values == null) return 0
        val (sel, a) = where(uri, selection, args) ?: return 0
        val n = Store.db(context!!).update("wallpapers", values, sel, a)
        if (n > 0) Store.notifyChanged(context!!)
        return n
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        val (sel, a) = where(uri, selection, args) ?: return 0
        val ctx = context!!
        val db = Store.db(ctx)
        // stored images of removed rows go with them
        val gone = ArrayList<String>()
        db.query("wallpapers", arrayOf("wallpaper_uri"), sel, a, null, null, null).use { while (it.moveToNext()) gone.add(it.getString(0)) }
        val n = db.delete("wallpapers", sel, a)
        for (u in gone) {
            val stillUsed = db.rawQuery("SELECT 1 FROM wallpapers WHERE wallpaper_uri=? LIMIT 1", arrayOf(u)).use { it.moveToFirst() }
            if (!stillUsed) Store.fileOfUri(ctx, u)?.delete()
        }
        if (n > 0) Store.notifyChanged(ctx)
        return n
    }

    private fun where(uri: Uri, selection: String?, args: Array<String>?): Pair<String?, Array<String>?>? = when (matcher.match(uri)) {
        1 -> selection to args
        2 -> {
            val id = ContentUris.parseId(uri).toString()
            (if (selection.isNullOrEmpty()) "_id=?" else "($selection) AND _id=?") to ((args ?: emptyArray()) + id)
        }
        else -> null
    }

    /** Read-only, by row id: no paths from the caller. */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (matcher.match(uri) != 3 || mode != "r") throw FileNotFoundException(uri.toString())
        val id = ContentUris.parseId(uri)
        val f = File(Store.filesDir(context!!), id.toString())
        if (!f.exists()) throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context!!
        if (method != C.METHOD_NEXT_LOCK) return null
        if (ctx.checkCallingOrSelfPermission(C.PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("${C.PERMISSION} required")
        }
        val changed = try {
            Actions.nextLock(ctx)
        } catch (e: Exception) {
            android.util.Log.w("SmartiscanWallpaper", "next_lock_wallpaper failed", e)
            false
        }
        return Bundle().apply { putBoolean("changed", changed) }
    }
}
