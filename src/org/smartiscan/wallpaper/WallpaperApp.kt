package org.smartiscan.wallpaper

import android.app.Application

class WallpaperApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Seeder.start(this)
    }
}
