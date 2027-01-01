package com.example.dowatch

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.bumptech.glide.Glide
import com.example.dowatch.data.AppDatabase

class Application : Application() {

    lateinit var database: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                ThemeManager.applyTheme(activity)
                if (activity is details || activity is usr_details) {
                    activity.theme.applyStyle(R.style.PosterWindowOverlay, true)
                }
            }

            private var activities = 0
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activities++
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) {
                ThemeManager.playPendingRevealIfAny(activity)
            }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) {
                activities--
                if (activities == 0 && !activity.isChangingConfigurations) LibraryCache.endSession()
            }
        })

        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "dowatch_database"
        ).build()
        LibraryCache.start(cacheDir)
        Glide.get(this).registry.prepend(LibraryCache.Key::class.java,
            java.io.InputStream::class.java, Artwork())
        val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        io.launch {
            database.showDao().savedIds().distinctUntilChanged().collect { LibraryCache.sync(it) }
        }
        io.launch {
            val prefs = getSharedPreferences("media_cache", MODE_PRIVATE)
            if (!prefs.getBoolean("migrated", false)) {
                Glide.get(this@Application).clearDiskCache()
                prefs.edit().putBoolean("migrated", true).apply()
            }
        }
    }
}
