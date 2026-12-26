package com.example

import android.app.Application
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

    val cloudSync: FirebaseCloudSyncRepository by lazy {
        FirebaseCloudSyncRepository(this)
    }

    override fun onCreate() {
        super.onCreate()
        val database = VideoEarnDatabase.getInstance(this)
        val prefs = AppPreferences(this)
        val fraudEngine = FraudProtectionEngine()
        val backendClient = RewardBackendClient()
        repository = VideoEarnRepository(database.dao(), prefs, fraudEngine, backendClient)
        adManager = AdNetworkManager(this)
        uploadManager = VideoUploadManager(this)
    }
}
