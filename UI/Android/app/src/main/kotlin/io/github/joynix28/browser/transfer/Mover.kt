// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.size
import androidx.core.content.FileProvider
import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.data.BrowserDatabase
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.home.ShortcutStore
import io.github.joynix28.browser.logins.Credentials
import io.github.joynix28.browser.logins.Logins
import io.github.joynix28.browser.logins.Passkeys
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.readAtMost
import io.github.joynix28.browser.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Packs what the user takes to another device, and unpacks it there. */
class Mover(
    private val context: Context,
    private val database: BrowserDatabase,
    private val logins: Logins,
    private val passkeys: Passkeys,
    private val shortcuts: ShortcutStore,
    private val settings: SettingsRepository,
) {
    /** Where the file is that the user sends, which the system may clear at any time. */
    private val directory = File(context.cacheDir, "transfer")

    /** What there is to take along, and how much of it. */
    suspend fun counts(): Map<Kind, Int> {
        passkeys.read()
        return mapOf(
            Kind.Passwords to database.logins().all().first().size,
            Kind.Passkeys to passkeys.all.value.size,
            Kind.Bookmarks to database.bookmarks().all().first().size,
            Kind.History to database.history().latest(MAXIMUM_HISTORY).first().size,
            Kind.Shortcuts to shortcuts.load().size,
            Kind.Settings to 1,
        ).filterValues { it > 0 }
    }

    /**
     * Writes a file that only the code opens. Returns null if that did not work.
     *
     * @param passkeySecret what opens the passkeys, if they come along.
     */
    suspend fun pack(kinds: Set<Kind>, passkeySecret: String?, code: TransferCode): File? {
        val theirPasskeys = if (Kind.Passkeys in kinds) passkeys.export(passkeySecret ?: return null) ?: return null else emptyList()
        val bookmarks = database.bookmarks()
        val luggage = Luggage(
            Credentials(if (Kind.Passwords in kinds) logins.export() else emptyList(), theirPasskeys),
            BookmarkFile.entriesOf(bookmarks.all().first(), bookmarks.folders().first()),
            if (Kind.History in kinds) database.history().latest(MAXIMUM_HISTORY).first() else emptyList(),
            shortcuts.load(),
            settings.export(),
        ).only(kinds)
        return withContext(Dispatchers.Default) {
            val sealed = SealedFile.seal(luggage.toBytes(), code)
            try {
                // NB: What was sent before is of no use any more, and it is for another code.
                directory.deleteRecursively()
                directory.mkdirs()
                File(directory, "Lagon ${LocalDate.now()}.$EXTENSION").also { it.writeBytes(sealed) }
            } catch (error: IOException) {
                Log.w(TAG, "The file could not be written", error)
                null
            }
        }
    }

    /** What is in a file that the user picked, or null if it cannot be read. */
    suspend fun read(file: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(file)?.use { it.readAtMost(MAXIMUM_SIZE) }
        } catch (error: IOException) {
            Log.w(TAG, "The file could not be read", error)
            null
        } catch (error: SecurityException) {
            Log.w(TAG, "The file may not be read", error)
            null
        }
    }

    /** What is in a file that [pack] wrote, or null if the code is another one. */
    suspend fun open(bytes: ByteArray, code: TransferCode): Luggage? = withContext(Dispatchers.Default) {
        SealedFile.open(bytes, code)?.let(Luggage::fromBytes)
    }

    /** Adds to what is there. Returns how much of each kind is new or has changed, without what there was nothing of. */
    suspend fun unpack(luggage: Luggage, passkeySecret: String?): Map<Kind, Int> = buildMap {
        if (luggage.credentials.logins.isNotEmpty()) put(Kind.Passwords, logins.import(luggage.credentials.logins))
        if (luggage.credentials.passkeys.isNotEmpty() && passkeySecret != null) {
            put(Kind.Passkeys, passkeys.import(passkeySecret, luggage.credentials.passkeys) ?: 0)
        }
        if (luggage.bookmarks.isNotEmpty()) {
            put(Kind.Bookmarks, database.bookmarks().addAll(luggage.bookmarks, System.currentTimeMillis()))
        }
        if (luggage.history.isNotEmpty()) {
            val now = System.currentTimeMillis()
            put(Kind.History, database.history().addMissing(luggage.history.map { it.copy(lastVisit = it.lastVisit.coerceIn(0, now)) }).count { it != -1L })
        }
        if (luggage.shortcuts.isNotEmpty()) {
            val known = shortcuts.load().map(Shortcut::url).toSet()
            val added = luggage.shortcuts.filter { it.url !in known && PageAddress(it.url).isOfWeb }
            added.forEach(shortcuts::add)
            put(Kind.Shortcuts, added.size)
        }
        luggage.settings?.let { if (settings.import(it)) put(Kind.Settings, 1) }
    }

    /** Hands a file to another application or device, which the user chooses. */
    fun send(activity: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).setType(MIME_TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(intent, null))
    }

    /** Puts a file where the user wants it. Returns whether that worked. */
    suspend fun keep(content: ByteArray, target: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(target, "wt")?.use { it.write(content) } != null
        } catch (error: IOException) {
            Log.w(TAG, "The file could not be written", error)
            false
        }
    }

    companion object {
        private const val TAG = "Mover"
        private const val MAXIMUM_SIZE = 64 * 1024 * 1024
        private const val MAXIMUM_HISTORY = 5_000
        const val EXTENSION = "lagon"
        const val MIME_TYPE = "application/octet-stream"
    }
}
