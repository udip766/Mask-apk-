package com.example

import android.app.Application
import com.example.data.local.VaultDatabase
import com.example.data.local.VaultPreferences
import com.example.data.repository.InstalledAppsLoader
import com.example.data.repository.VaultRepository

class AegisLockApplication : Application() {

    lateinit var vaultRepository: VaultRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = VaultDatabase.getInstance(this)
        val preferences = VaultPreferences(this)
        val appsLoader = InstalledAppsLoader(this)
        vaultRepository = VaultRepository(
            dao = database.vaultDao(),
            preferences = preferences,
            appsLoader = appsLoader
        )
    }
}
