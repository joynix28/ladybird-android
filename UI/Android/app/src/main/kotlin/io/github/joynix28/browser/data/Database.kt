package io.github.joynix28.browser.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A page that was visited, with how often. */
@Entity(tableName = "history", indices = [Index("lastVisit")])
data class HistoryEntry(
    @PrimaryKey val url: String,
    val title: String,
    val lastVisit: Long,
    val visitCount: Int = 1,
)

@Entity(tableName = "bookmarks", indices = [Index("url", unique = true)])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val createdAt: Long,
    val position: Long = createdAt,
)

/** The icon of a site, as a PNG. */
@Entity(tableName = "icons")
data class SiteIcon(@PrimaryKey val host: String, val png: ByteArray) {
    override fun equals(other: Any?) = other is SiteIcon && host == other.host && png.contentEquals(other.png)

    override fun hashCode() = 31 * host.hashCode() + png.contentHashCode()
}

/** A download that ended, which stays on the list until the user removes it. */
@Entity(tableName = "downloads")
data class FinishedDownload(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val url: String,
    val size: Long,
    val mimeType: String,
    /** Where the system keeps the file. */
    val contentUri: String,
    val finishedAt: Long,
)

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY lastVisit DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<HistoryEntry>>

    @Query(
        "SELECT * FROM history WHERE url LIKE '%' || :text || '%' ESCAPE '\\' OR title LIKE '%' || :text || '%' ESCAPE '\\' " +
            "ORDER BY visitCount DESC, lastVisit DESC LIMIT :limit",
    )
    suspend fun search(text: String, limit: Int): List<HistoryEntry>

    @Query("SELECT * FROM history ORDER BY visitCount DESC, lastVisit DESC LIMIT :limit")
    fun mostVisited(limit: Int): Flow<List<HistoryEntry>>

    @Query("UPDATE history SET lastVisit = :time, visitCount = visitCount + 1 WHERE url = :url")
    suspend fun addVisit(url: String, time: Long): Int

    @Query("UPDATE history SET title = :title WHERE url = :url")
    suspend fun setTitle(url: String, title: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntry)

    @Transaction
    suspend fun record(url: String, title: String, time: Long) {
        if (addVisit(url, time) == 0) insert(HistoryEntry(url, title, time)) else if (title.isNotEmpty()) setTitle(url, title)
    }

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun remove(url: String)

    @Query("DELETE FROM history WHERE lastVisit >= :time")
    suspend fun removeSince(time: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY position")
    fun all(): Flow<List<Bookmark>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun contains(url: String): Flow<Boolean>

    @Query(
        "SELECT * FROM bookmarks WHERE url LIKE '%' || :text || '%' ESCAPE '\\' OR title LIKE '%' || :text || '%' ESCAPE '\\' " +
            "ORDER BY position LIMIT :limit",
    )
    suspend fun search(text: String, limit: Int): List<Bookmark>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(bookmark: Bookmark): Long

    @Update
    suspend fun update(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun remove(url: String)
}

@Dao
interface IconDao {
    @Query("SELECT * FROM icons")
    fun all(): Flow<List<SiteIcon>>

    @Query("SELECT png FROM icons WHERE host = :host")
    suspend fun find(host: String): ByteArray?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(icon: SiteIcon)

    @Query("DELETE FROM icons")
    suspend fun removeAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY finishedAt DESC")
    fun all(): Flow<List<FinishedDownload>>

    @Insert
    suspend fun add(download: FinishedDownload): Long

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun removeAll()
}

@Database(
    entities = [HistoryEntry::class, Bookmark::class, SiteIcon::class, FinishedDownload::class],
    version = 1,
    exportSchema = false,
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao

    abstract fun bookmarks(): BookmarkDao

    abstract fun icons(): IconDao

    abstract fun downloads(): DownloadDao

    companion object {
        fun open(context: Context): BrowserDatabase =
            Room.databaseBuilder(context, BrowserDatabase::class.java, "browser.db").build()
    }
}

/** The text with the characters that LIKE gives a meaning to taken as they are. */
fun escapeForLike(text: String): String = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
