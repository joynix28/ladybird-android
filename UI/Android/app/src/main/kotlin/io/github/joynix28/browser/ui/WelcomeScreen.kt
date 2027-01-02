package io.github.joynix28.browser.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.pages.SearchEngineIcons
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.ProtectionLevel
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.Shield

private enum class Step { Search, Protection, Permissions }

/** Has the user arrange the browser the first time, and whenever the user asks for it again. */
@Composable
fun WelcomeScreen(
    settings: BrowserSettings,
    icons: SearchEngineIcons,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onDone: () -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = Step.entries[index]
    val isLast = index == Step.entries.lastIndex

    BackHandler { if (index == 0) onDone() else index-- }
    Scaffold(
        Modifier.testTag("welcome"),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onDone, Modifier.testTag("welcome_skip")) { if (!isLast) Text(stringResource(R.string.welcome_skip)) }
                    Button({ if (isLast) onDone() else index++ }, Modifier.testTag("welcome_next")) {
                        Text(stringResource(if (isLast) R.string.welcome_done else R.string.action_next))
                    }
                }
            }
        },
    ) { padding ->
        // Each step starts at its top.
        key(step) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 12.dp)) {
                        Image(
                            painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                        )
                        Text(
                            stringResource(step.title),
                            Modifier.padding(top = 20.dp).semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                }
                when (step) {
                    Step.Search -> searchStep(settings, icons, onChange)
                    Step.Protection -> protectionStep(settings.protection) { change ->
                        onChange { it.copy(protection = change(it.protection)) }
                    }
                    Step.Permissions -> permissionStep()
                }
            }
        }
    }
}

@get:StringRes
private val Step.title: Int
    get() = when (this) {
        Step.Search -> R.string.welcome_search_title
        Step.Protection -> R.string.welcome_protection_title
        Step.Permissions -> R.string.welcome_permissions_title
    }

private fun LazyListScope.searchStep(
    settings: BrowserSettings,
    icons: SearchEngineIcons,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
) = items(SearchEngine.entries.filter { it != SearchEngine.Own }) { engine ->
    EngineRow(engine, settings.searchEngine == engine, icons, "engine_${engine.name}") { onChange { it.copy(searchEngine = engine) } }
}

private fun LazyListScope.protectionStep(protection: Protection, onChange: ((Protection) -> Protection) -> Unit) {
    items(ProtectionLevel.entries) { level ->
        LevelRow(level, protection) { onChange { it.copy(shields = level.shields, lists = emptyMap()) } }
    }
    item { Separator() }
    items(Shield.entries) { shield ->
        SwitchRow(
            stringResource(shield.label),
            shield in protection.shields,
            { isUp -> onChange { it.withShield(shield, isUp) } },
            Modifier.testTag("shield_${shield.name.lowercase()}"),
        )
    }
}

/** What the system lets the browser do. Sites still have to ask for it one by one. */
private fun LazyListScope.permissionStep() {
    item { DefaultBrowserRow() }
    item { Separator() }
    item { SectionTitle(stringResource(R.string.welcome_permissions)) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item { SystemPermission(Permission.Notifications, listOf(Manifest.permission.POST_NOTIFICATIONS)) }
    }
    item { SystemPermission(Permission.Camera, listOf(Manifest.permission.CAMERA)) }
    item { SystemPermission(Permission.Microphone, listOf(Manifest.permission.RECORD_AUDIO)) }
    item { SystemPermission(Permission.Location, LocationSource.PERMISSIONS.toList()) }
}

@Composable
private fun SystemPermission(permission: Permission, names: List<String>) {
    val context = LocalContext.current
    var isGranted by remember { mutableStateOf(names.any(context::isGranted)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        isGranted = names.any(context::isGranted)
    }
    SwitchRow(
        stringResource(permission.label),
        isGranted,
        { if (!isGranted) launcher.launch(names.toTypedArray()) },
        icon = permission.icon,
    )
}

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Has the links of other applications open here. */
@Composable
private fun DefaultBrowserRow() {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
    }
    SwitchRow(
        stringResource(R.string.settings_default_browser),
        isDefault,
        { if (!isDefault) requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) },
        icon = R.drawable.ic_apps,
        isEnabled = roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER),
    )
}
