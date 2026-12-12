package com.permitrack.app

import android.app.Application
import com.permitrack.app.data.PermissionRepository
import com.permitrack.app.data.PermiTrackDatabase

class PermiTrackApplication : Application() {
    lateinit var repository: PermissionRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = PermissionRepository(this, PermiTrackDatabase.create(this))
    }
}
