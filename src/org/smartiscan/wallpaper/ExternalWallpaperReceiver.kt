package org.smartiscan.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** system_server tells us another app set a wallpaper (A11 WallpaperChangedReceiver). */
class ExternalWallpaperReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != C.ACTION_EXTERNAL) return
        if (intent.getStringExtra("package") == context.packageName) return
        val which = intent.getIntExtra("which", 0)
        if (which == 0) return
        val pending = goAsync()
        Thread {
            try {
                Actions.importExternal(context.applicationContext, which)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
