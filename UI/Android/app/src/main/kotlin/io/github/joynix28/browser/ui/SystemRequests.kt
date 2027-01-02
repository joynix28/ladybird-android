package io.github.joynix28.browser.ui

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.engine.PickedFile
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.tabs.Tab
import java.io.FileNotFoundException

/** Has the system ask the user for what a page needs: files, and what the browser itself is not allowed yet. */
@Composable
fun SystemRequests(browser: Browser, question: Question?) {
    when (question) {
        is Question.PickFiles -> FilePicker(browser, question)
        is Question.CaptureAuthorization -> CaptureRequest(browser, question)
        is Question.PasskeySecret -> PasskeyRequest(browser, question)
        else -> {}
    }
}

/** Has the system verify the user before a site gets to sign the user in with a passkey. */
@Composable
private fun PasskeyRequest(browser: Browser, question: Question.PasskeySecret) {
    val activity = LocalActivity.current
    val title = stringResource(R.string.passkeys)
    val subtitle = stringResource(R.string.passkeys_for, question.site)
    LaunchedEffect(question.id) {
        val secret = activity?.let { browser.passkeySecret.get(it, title, subtitle, question.isNew) }
        browser.engine.commands.answer(question, secret)
        browser.questions.remove(question.id)
    }
}

@Composable
private fun CaptureRequest(browser: Browser, question: Question.CaptureAuthorization) {
    val context = LocalContext.current
    val permission = when (question.permission) {
        Permission.Camera -> Manifest.permission.CAMERA
        else -> Manifest.permission.RECORD_AUDIO
    }

    fun answer(isGranted: Boolean) {
        browser.engine.commands.answer(question, isGranted)
        browser.questions.remove(question.id)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), ::answer)
    LaunchedEffect(question.id) {
        if (context.isGranted(permission)) answer(true) else launcher.launch(permission)
    }
}

/**
 * Asks for the network that the device is in once the user goes to an address there, as Android 17 keeps that network from
 * applications otherwise.
 */
@Composable
fun LocalNetworkRequest(browser: Browser, tab: Tab?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return
    val context = LocalContext.current
    val viewId by rememberUpdatedState(tab?.viewId)
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) viewId?.let { browser.engine.commands.reload(it) }
    }
    val isNeeded = tab?.address?.isOnLocalNetwork == true
    LaunchedEffect(isNeeded) {
        if (!isNeeded || hasAsked || context.isGranted(Manifest.permission.ACCESS_LOCAL_NETWORK)) return@LaunchedEffect
        hasAsked = true
        launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
    }
}

/**
 * Asks for what the browser needs to do what the user just allowed a site. The site only hears of it afterwards, as it
 * would fail at once otherwise.
 */
@Composable
fun rememberPermissionRequester(): (Permission, () -> Unit) -> Unit {
    val context = LocalContext.current
    var onDone by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onDone?.invoke()
        onDone = null
    }
    return request@{ permission, done ->
        val needed = when (permission) {
            Permission.Location -> LocationSource.PERMISSIONS
            Permission.Camera -> arrayOf(Manifest.permission.CAMERA)
            Permission.Microphone -> arrayOf(Manifest.permission.RECORD_AUDIO)
            Permission.Notifications ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    emptyArray()
                }
        }
        if (needed.isEmpty() || needed.any(context::isGranted)) {
            done()
            return@request
        }
        onDone = done
        launcher.launch(needed)
    }
}

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun FilePicker(browser: Browser, question: Question.PickFiles) {
    val context = LocalContext.current

    fun answer(uris: List<Uri>) {
        val files = uris.mapNotNull { openFile(context.contentResolver, it) }
        browser.engine.commands.answer(question, files)
        browser.questions.remove(question.id)
    }

    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), ::answer)
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { answer(listOfNotNull(it)) }
    val pictures = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(), ::answer)
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { answer(listOfNotNull(it)) }

    LaunchedEffect(question.id) {
        val types = mimeTypes(question.types)
        val visualMedia = visualMediaType(types)
        when {
            // The picker of the system for pictures shows the browser only those that the user picks.
            visualMedia != null && question.allowsMultiple -> pictures.launch(PickVisualMediaRequest(visualMedia))
            visualMedia != null -> picture.launch(PickVisualMediaRequest(visualMedia))
            question.allowsMultiple -> documents.launch(types.toTypedArray())
            else -> document.launch(types.toTypedArray())
        }
    }
}

/**
 * The kinds of files that a page accepts, from the types and the file name extensions that it gives.
 *
 * @param typeOfExtension what the system makes of an extension, if it knows it.
 */
internal fun mimeTypes(
    accepted: List<String>,
    typeOfExtension: (String) -> String? = MimeTypeMap.getSingleton()::getMimeTypeFromExtension,
): List<String> {
    val types = accepted.map { type ->
        val name = type.lowercase()
        if (name.startsWith(".")) typeOfExtension(name.drop(1)) else name.takeIf { '/' in it }
    }
    // A file of a kind that the system does not know could not be picked if only those of the others were shown.
    return if (types.isEmpty() || null in types) listOf("*/*") else types.filterNotNull().distinct()
}

private fun visualMediaType(types: List<String>): ActivityResultContracts.PickVisualMedia.VisualMediaType? = when {
    types.all { it.startsWith("image/") } -> ActivityResultContracts.PickVisualMedia.ImageOnly
    types.all { it.startsWith("video/") } -> ActivityResultContracts.PickVisualMedia.VideoOnly
    types.all { it.startsWith("image/") || it.startsWith("video/") } -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
    else -> null
}

/** Opens a file for the engine, which closes it. */
private fun openFile(resolver: ContentResolver, uri: Uri): PickedFile? {
    val descriptor = try {
        resolver.openFileDescriptor(uri, "r")?.detachFd() ?: return null
    } catch (_: FileNotFoundException) {
        return null
    } catch (_: SecurityException) {
        return null
    }
    var name = uri.lastPathSegment.orEmpty()
    var lastModified: Long? = null
    resolver.query(uri, null, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use
        cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cursor.getString(it) ?: name }
        cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED).takeIf { it >= 0 && !cursor.isNull(it) }
            ?.let { lastModified = cursor.getLong(it) }
    }
    return PickedFile(name, descriptor, lastModified)
}
