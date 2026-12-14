package nox.kiwami.connections.links

import android.app.Application
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import nox.kiwami.connections.history.SyncHistoryDao
import nox.kiwami.connections.history.SyncHistoryEntry
import nox.kiwami.connections.local.LocalListDao
import nox.kiwami.connections.local.LocalListEntry
import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncJobDao
import nox.kiwami.media.images.MediaImage
import nox.kiwami.media.images.MediaImageDao
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Database(entities = [TrackerLink::class, SyncJob::class, MediaImage::class, SyncHistoryEntry::class,
        LocalListEntry::class],
    version = 7, exportSchema = true)
abstract class LinkDatabase : RoomDatabase() {
    abstract fun links(): TrackerLinkDao

    abstract fun syncJobs(): SyncJobDao

    abstract fun mediaImages(): MediaImageDao

    abstract fun syncHistory(): SyncHistoryDao

    abstract fun localList(): LocalListDao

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

        private val migration4To5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_jobs ADD COLUMN origin TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_history (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "trackerId TEXT NOT NULL, " +
                        "anilistId INTEGER NOT NULL, " +
                        "remoteId INTEGER NOT NULL, " +
                        "isAnime INTEGER NOT NULL, " +
                        "title TEXT, " +
                        "origin TEXT NOT NULL, " +
                        "beforeJson TEXT, " +
                        "afterJson TEXT, " +
                        "undoable INTEGER NOT NULL, " +
                        "undone INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "undoneAt INTEGER)"
                )
            }
        }

        private val migration5To6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracker_links ADD COLUMN remoteCover TEXT")
            }
        }

        private val migration6To7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS local_list (" +
                        "anilistId INTEGER NOT NULL, " +
                        "isAnime INTEGER NOT NULL, " +
                        "status TEXT, " +
                        "progress INTEGER, " +
                        "progressVolumes INTEGER, " +
                        "score INTEGER, " +
                        "repeat INTEGER, " +
                        "startedAt TEXT, " +
                        "completedAt TEXT, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(anilistId))"
                )
            }
        }

        private fun build(): LinkDatabase = Room.databaseBuilder(
            Injekt.get<Application>(),
            LinkDatabase::class.java,
            "kiwami_links.db"
        ).addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6, migration6To7).build()
    }
}
