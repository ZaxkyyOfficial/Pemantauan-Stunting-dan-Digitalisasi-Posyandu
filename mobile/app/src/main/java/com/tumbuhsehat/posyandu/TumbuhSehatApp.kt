package com.tumbuhsehat.posyandu

import android.app.Application
import com.tumbuhsehat.posyandu.data.local.AppDatabase

class TumbuhSehatApp : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getDatabase(this)
    }

    companion object {
        lateinit var instance: TumbuhSehatApp
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        val sessionManager = com.tumbuhsehat.posyandu.data.local.SessionManager(this)
        com.tumbuhsehat.posyandu.data.remote.RetrofitClient.updateBaseUrl(sessionManager.customBaseUrl)

        try {
            com.tumbuhsehat.posyandu.worker.SyncWorker.enqueuePeriodicSync(this)
        } catch (_: Exception) {
        }
    }
}
