package nox.kiwami.connections.links

import android.app.Application
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Database(entities = [TrackerLink::class], version = 1, exportSchema = true)
abstract class LinkDatabase : RoomDatabase() {
    abstract fun links(): TrackerLinkDao

    companion object {
        @Volatile
        private var instance: LinkDatabase? = null

        fun get(): LinkDatabase = instance ?: synchronized(this) {
            instance ?: build().also { instance = it }
        }

        private fun build(): LinkDatabase = Room.databaseBuilder(
            Injekt.get<Application>(),
            LinkDatabase::class.java,
            "kiwami_links.db"
        ).build()
    }
}
