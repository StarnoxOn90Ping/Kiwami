package nox.kiwami.connections.links

import android.app.Application
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncJobDao
import nox.kiwami.media.images.MediaImage
import nox.kiwami.media.images.MediaImageDao
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Database(entities = [TrackerLink::class, SyncJob::class, MediaImage::class], version = 4, exportSchema = true)
abstract class LinkDatabase : RoomDatabase() {
    abstract fun links(): TrackerLinkDao

    abstract fun syncJobs(): SyncJobDao

    abstract fun mediaImages(): MediaImageDao

    companion object {
        @Volatile
        private var instance: LinkDatabase? = null

        fun get(): LinkDatabase = instance ?: synchronized(this) {
            instance ?: build().also { instance = it }
        }

        private val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_jobs (" +
                        "trackerId TEXT NOT NULL, " +
                        "anilistId INTEGER NOT NULL, " +
                        "isAnime INTEGER, " +
                        "payload TEXT NOT NULL, " +
                        "status TEXT NOT NULL, " +
                        "attempts INTEGER NOT NULL, " +
                        "lastError TEXT, " +
                        "queuedAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(trackerId, anilistId))"
                )
            }
        }

        private val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracker_links ADD COLUMN anilistTitle TEXT")
            }
        }

        private val migration3To4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS media_images (" +
                        "anilistId INTEGER NOT NULL, " +
                        "source TEXT NOT NULL, " +
                        "coverUrl TEXT, " +
                        "bannerUrl TEXT, " +
                        "fetchedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(anilistId, source))"
                )
            }
        }

        private fun build(): LinkDatabase = Room.databaseBuilder(
            Injekt.get<Application>(),
            LinkDatabase::class.java,
            "kiwami_links.db"
        ).addMigrations(migration1To2, migration2To3, migration3To4).build()
    }
}
