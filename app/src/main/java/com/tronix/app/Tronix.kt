package com.tronix.app

import android.app.Application
import androidx.room.Room
import com.tronix.app.data.BackupTask
import com.tronix.app.data.Database
import com.tronix.app.media.Imports

class Tronix : Application() {
    val db by lazy {
        Room.databaseBuilder(this, Database::class.java, "library.db")
            .addMigrations(
                object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS Preset (name TEXT NOT NULL PRIMARY KEY, speed REAL NOT NULL, pitch REAL NOT NULL, bass REAL NOT NULL, gain REAL NOT NULL, reverb REAL NOT NULL, fadeIn REAL NOT NULL, fadeOut REAL NOT NULL)"
                        )
                    }
                }
            )
            .build()
    }
    val imports by lazy { Imports(this, db) }
    val backup by lazy { BackupTask(this) }

    override fun onCreate() {
        super.onCreate()
        imports
    }
}
