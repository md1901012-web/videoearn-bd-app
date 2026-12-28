package com.example

import android.app.Application
import android.content.Context
import com.example.crash.CrashHandler
import com.example.data.ads.AdNetworkManager
import com.example.data.cloud.FirebaseCloudSyncRepository
import com.example.data.local.VideoEarnDatabase
import com.example.data.prefs.AppPreferences
import com.example.data.remote.RewardBackendClient
import com.example.data.repository.VideoEarnRepository
import com.example.data.security.FraudProtectionEngine
import com.example.data.upload.VideoUploadManager

class VideoEarnApp : Application() {

    lateinit var repository: VideoEarnRepository
        private set

    lateinit var adManager: AdNetworkManager
        private set

    lateinit var uploadManager: VideoUploadManager
        private set

    @Volatile
    var startupFailureReport: String? = null
        private set

    val cloudSync: FirebaseCloudSyncRepository? by lazy {
        if (com.example.data.cloud.isFirebaseInitialized(this)) {
            try {
                FirebaseCloudSyncRepository(this)
            } catch (e: Throwable) {
                android.util.Log.w("VideoEarnApp", "Cloud sync unavailable: ${e.message}")
                null
            }
        } else {
            android.util.Log.w("VideoEarnApp", "FirebaseApp not initialized — cloud sync disabled for this build.")
            null
        }
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (base != null) {
            CrashHandler.install(base)
            CrashHandler.beginStartupSession(base)
            CrashHandler.recordStep(base, "APP_ATTACH_BASE_CONTEXT")
        }
    }

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        CrashHandler.recordStep(this, "APP_ONCREATE_START")
        try {
            val database = VideoEarnDatabase.getInstance(this)
            CrashHandler.recordStep(this, "APP_ROOM_INSTANCE_OK")
            val prefs = AppPreferences(this)
            CrashHandler.recordStep(this, "APP_PREFS_OK")
            val fraudEngine = FraudProtectionEngine()
            val backendClient = RewardBackendClient()
            repository = VideoEarnRepository(database.dao(), prefs, fraudEngine, backendClient)
            CrashHandler.recordStep(this, "APP_REPOSITORY_OK")
            adManager = AdNetworkManager(this)
            CrashHandler.recordStep(this, "APP_AD_MANAGER_OK")
            uploadManager = VideoUploadManager(this)
            CrashHandler.recordStep(this, "APP_UPLOAD_MANAGER_OK")
        } catch (t: Throwable) {
            startupFailureReport = CrashHandler.recordStartupFailure(this, "VideoEarnApp.onCreate", t)
        }
    }
}
