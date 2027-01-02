// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.data

import android.content.Context
import androidx.room.ColumnInfo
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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** The folder that it is in, or null outside of all of them. */
    val folder: Long? = null,
    /** Whether a new tab shows it. */
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
)

/** Keeps bookmarks that belong together, and other folders. */
@Entity(tableName = "folders")
data class BookmarkFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parent: Long? = null,
    val createdAt: Long,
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

    /** Returns -1 for each page that is there already, which stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMissing(entries: List<HistoryEntry>): List<Long>

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun remove(url: String)

    @Query("DELETE FROM history WHERE lastVisit >= :time")
    suspend fun removeSince(time: Long)

    @Query("DELETE FROM history WHERE lastVisit < :time")
    suspend fun removeBefore(time: Long)

    @Query("DELETE FROM history WHERE url LIKE '%://' || :host || '/%' ESCAPE '\\'")
    suspend fun removeSite(host: String)

    @Query(
        "SELECT * FROM history WHERE url LIKE '%' || :text || '%' ESCAPE '\\' OR title LIKE '%' || :text || '%' ESCAPE '\\' " +
            "ORDER BY lastVisit DESC LIMIT :limit",
    )
    fun find(text: String, limit: Int): Flow<List<HistoryEntry>>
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

    @Query("SELECT url FROM bookmarks")
    suspend fun urls(): List<String>

    @Query("UPDATE bookmarks SET folder = :to WHERE folder = :from")
    suspend fun moveAll(from: Long, to: Long?)

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun folders(): Flow<List<BookmarkFolder>>

    @Insert
    suspend fun addFolder(folder: BookmarkFolder): Long

    @Update
    suspend fun updateFolder(folder: BookmarkFolder)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("UPDATE folders SET parent = :to WHERE parent = :from")
    suspend fun moveFolders(from: Long, to: Long?)

    /** Takes a folder apart. What was in it goes to where the folder was. */
    @Transaction
    suspend fun removeFolder(folder: BookmarkFolder) {
        moveAll(folder.id, folder.parent)
        moveFolders(folder.id, folder.parent)
        deleteFolder(folder.id)
    }

    /** Adds what another browser kept, apart from the pages that are here already. Returns how many there were. */
    @Transaction
    suspend fun addAll(entries: List<BookmarkFile.Entry>, now: Long, parent: Long? = null): Int {
        val known = urls().toMutableSet()
        var position = now
        suspend fun add(entries: List<BookmarkFile.Entry>, parent: Long?): Int = entries.sumOf { entry ->
            when (entry) {
                is BookmarkFile.Folder -> add(entry.entries, addFolder(BookmarkFolder(name = entry.name, parent = parent, createdAt = now)))
                is BookmarkFile.Page -> if (known.add(entry.url)) {
                    add(Bookmark(url = entry.url, title = entry.title, createdAt = entry.addedAt ?: now, position = position++, folder = parent))
                    1
                } else {
                    0
                }
            }
        }
        return add(entries, parent)
    }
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

/** Who the user is on a site. */
@Entity(tableName = "logins", indices = [Index(value = ["origin", "userName"], unique = true)])
data class Login(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The scheme, the host and the port of the site, such as "https://example.com". */
    val origin: String,
    val userName: String,
    /** The password, as [io.github.joynix28.browser.logins.LoginCipher] encrypts it. */
    val sealedPassword: String,
    val createdAt: Long,
    val lastUsed: Long = createdAt,
)

@Dao
interface LoginDao {
    @Query("SELECT * FROM logins ORDER BY lastUsed DESC")
    fun all(): Flow<List<Login>>

    @Query("SELECT * FROM logins WHERE origin = :origin AND userName = :userName")
    suspend fun find(origin: String, userName: String): Login?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(login: Login): Long

    @Query("UPDATE logins SET lastUsed = :time WHERE id = :id")
    suspend fun setLastUsed(id: Long, time: Long)

    @Query("DELETE FROM logins WHERE id = :id")
    suspend fun remove(id: Long)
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

    @Query("DELETE FROM downloads WHERE finishedAt >= :time")
    suspend fun removeSince(time: Long)
}

@Database(
    entities = [
        HistoryEntry::class, Bookmark::class, BookmarkFolder::class, SiteIcon::class, FinishedDownload::class, Login::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao

    abstract fun bookmarks(): BookmarkDao

    abstract fun icons(): IconDao

    abstract fun downloads(): DownloadDao

    abstract fun logins(): LoginDao

    companion object {
        fun open(context: Context): BrowserDatabase =
            Room.databaseBuilder(context, BrowserDatabase::class.java, "browser.db").addMigrations(FoldersForBookmarks, Logins).build()
    }

    /** From the first betas, in which all bookmarks were in one list. */
    internal object FoldersForBookmarks : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `folder` INTEGER")
            db.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                    "`parent` INTEGER, `createdAt` INTEGER NOT NULL)",
            )
        }
    }

    internal object Logins : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `logins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `origin` TEXT NOT NULL, " +
                    "`userName` TEXT NOT NULL, `sealedPassword` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastUsed` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_logins_origin_userName` ON `logins` (`origin`, `userName`)")
        }
    }
}

/** The text with the characters that LIKE gives a meaning to taken as they are. */
fun escapeForLike(text: String): String = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
