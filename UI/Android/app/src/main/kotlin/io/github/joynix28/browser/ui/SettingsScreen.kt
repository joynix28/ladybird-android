package io.github.joynix28.browser.ui

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.SettingsRepository
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarPosition
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(browser: Browser, settings: BrowserSettings, onShowWelcome: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()

    fun update(change: (BrowserSettings) -> BrowserSettings) {
        scope.launch { browser.settingsRepository.update(change) }
    }

    BrowserPage(stringResource(R.string.settings), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SectionTitle(stringResource(R.string.settings_appearance))
            RowGroup {
                ChoiceRow(
                    R.drawable.ic_dark_mode,
                    stringResource(R.string.settings_theme),
                    Theme.entries,
                    settings.theme,
                    { stringResource(it.label) },
                ) { update { settings -> settings.copy(theme = it) } }
                SwitchRow(
                    R.drawable.ic_palette,
                    stringResource(R.string.settings_dynamic_color),
                    settings.usesDynamicColor,
                    stringResource(R.string.settings_dynamic_color_text),
                ) { isChecked -> update { it.copy(usesDynamicColor = isChecked) } }
                ChoiceRow(
                    R.drawable.ic_toolbar,
                    stringResource(R.string.settings_toolbar),
                    ToolbarPosition.entries,
                    settings.toolbarPosition,
                    { stringResource(it.label) },
                ) { update { settings -> settings.copy(toolbarPosition = it) } }
            }

            SectionTitle(stringResource(R.string.settings_search))
            RowGroup {
                ChoiceRow(
                    R.drawable.ic_search,
                    stringResource(R.string.settings_search_engine),
                    SearchEngine.entries,
                    settings.searchEngine,
                    { it.title },
                ) { update { settings -> settings.copy(searchEngine = it) } }
                SwitchRow(
                    R.drawable.ic_language,
                    stringResource(R.string.settings_suggestions),
                    settings.showsSearchSuggestions,
                    stringResource(R.string.settings_suggestions_text),
                ) { isChecked -> update { it.copy(showsSearchSuggestions = isChecked) } }
            }

            SectionTitle(stringResource(R.string.settings_privacy))
            RowGroup {
                SwitchRow(
                    R.drawable.ic_shield,
                    stringResource(R.string.settings_block_trackers),
                    settings.blocksTrackers,
                    stringResource(R.string.settings_block_trackers_text),
                ) { isChecked -> update { it.copy(blocksTrackers = isChecked) } }
                SwitchRow(
                    R.drawable.ic_warning,
                    stringResource(R.string.settings_block_dangerous),
                    settings.blocksDangerousSites,
                    stringResource(R.string.settings_block_dangerous_text),
                ) { isChecked -> update { it.copy(blocksDangerousSites = isChecked) } }
                SwitchRow(
                    R.drawable.ic_cookie,
                    stringResource(R.string.settings_hide_cookie_notices),
                    settings.hidesCookieNotices,
                    stringResource(R.string.settings_hide_cookie_notices_text),
                ) { isChecked -> update { it.copy(hidesCookieNotices = isChecked) } }
                SwitchRow(
                    R.drawable.ic_lock,
                    stringResource(R.string.settings_https),
                    settings.prefersHttps,
                    stringResource(R.string.settings_https_text),
                ) { isChecked -> update { it.copy(prefersHttps = isChecked) } }
                SwitchRow(
                    R.drawable.ic_person,
                    stringResource(R.string.settings_privacy_signal),
                    settings.sendsPrivacySignal,
                    stringResource(R.string.settings_privacy_signal_text),
                ) { isChecked -> update { it.copy(sendsPrivacySignal = isChecked) } }
                ChoiceRow(
                    R.drawable.ic_dns,
                    stringResource(R.string.settings_dns),
                    DnsProvider.entries,
                    settings.dnsProvider,
                    { it.title ?: stringResource(R.string.settings_dns_system) },
                ) { update { settings -> settings.copy(dnsProvider = it) } }
                SwitchRow(
                    R.drawable.ic_private,
                    stringResource(R.string.settings_hide_private),
                    settings.hidesPrivateTabsInRecents,
                    stringResource(R.string.settings_hide_private_text),
                ) { isChecked -> update { it.copy(hidesPrivateTabsInRecents = isChecked) } }
                SwitchRow(
                    R.drawable.ic_history,
                    stringResource(R.string.settings_clear_on_exit),
                    settings.clearsHistoryOnExit,
                    stringResource(R.string.settings_clear_on_exit_text),
                ) { isChecked -> update { it.copy(clearsHistoryOnExit = isChecked) } }
            }

            SectionTitle(stringResource(R.string.settings_pages))
            RowGroup {
                ZoomSetting(settings.zoomPercent) { percent -> update { it.copy(zoomPercent = percent) } }
                SwitchRow(
                    R.drawable.ic_dark_mode,
                    stringResource(R.string.settings_darken),
                    settings.darkensPages,
                    stringResource(R.string.settings_darken_text),
                ) { isChecked -> update { it.copy(darkensPages = isChecked) } }
                SwitchRow(
                    R.drawable.ic_desktop,
                    stringResource(R.string.settings_desktop),
                    settings.requestsDesktopSites,
                ) { isChecked -> update { it.copy(requestsDesktopSites = isChecked) } }
                SwitchRow(
                    R.drawable.ic_volume_off,
                    stringResource(R.string.settings_autoplay),
                    settings.blocksAutoplay,
                    stringResource(R.string.settings_autoplay_text),
                ) { isChecked -> update { it.copy(blocksAutoplay = isChecked) } }
                SwitchRow(
                    R.drawable.ic_tab,
                    stringResource(R.string.settings_restore),
                    settings.restoresTabs,
                ) { isChecked -> update { it.copy(restoresTabs = isChecked) } }
            }

            SectionTitle(stringResource(R.string.settings_system))
            SystemSettings(onShowWelcome)
            About(browser)
        }
    }
}

@Composable
private fun SystemSettings(onShowWelcome: () -> Unit) {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
    }
    RowGroup {
        if (roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
            ActionRow(
                R.drawable.ic_star,
                stringResource(R.string.settings_default_browser),
                stringResource(if (isDefault) R.string.settings_default_browser_done else R.string.settings_default_browser_text),
            ) {
                if (!isDefault) requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
            }
        }
        ActionRow(R.drawable.ic_notification, stringResource(R.string.settings_notifications)) {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActionRow(R.drawable.ic_language, stringResource(R.string.settings_language)) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }
        }
        ActionRow(
            R.drawable.ic_menu_book,
            stringResource(R.string.settings_welcome),
            stringResource(R.string.settings_welcome_text),
            onShowWelcome,
        )
    }
}

@Composable
private fun About(browser: Browser) {
    SectionTitle(stringResource(R.string.settings_about))
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            stringResource(R.string.about_engine),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { browser.tabs.open(SOURCE_URL) }) { Text(stringResource(R.string.about_source)) }
    }
}

private const val SOURCE_URL = "https://github.com/joynix28/ladybird-android"

@Composable
private fun ActionRow(icon: Int, title: String, subtitle: String? = null, onClick: () -> Unit) = ListRow(
    headlineContent = { Text(title) },
    modifier = Modifier.clickable(onClick = onClick),
    supportingContent = subtitle?.let { { Text(it) } },
    leadingContent = { BrowserIcon(icon, null) },
)

/** One of a few choices, which a dialog lists. */
@Composable
private fun <T> ChoiceRow(
    icon: Int,
    title: String,
    choices: List<T>,
    chosen: T,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    ActionRow(icon, title, label(chosen)) { isOpen = true }
    if (!isOpen) return
    AlertDialog(
        onDismissRequest = { isOpen = false },
        confirmButton = { TextButton(onClick = { isOpen = false }) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEach { choice ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(choice == chosen, role = Role.RadioButton) {
                                isOpen = false
                                onChoose(choice)
                            }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(choice == chosen, onClick = null)
                        Text(label(choice), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
    )
}

@Composable
private fun ZoomSetting(percent: Int, onChange: (Int) -> Unit) {
    val title = stringResource(R.string.settings_zoom)
    val range = SettingsRepository.ZOOM_RANGE
    val state = remember(percent) {
        SliderState(percent.toFloat(), trackRange = range.first.toFloat()..range.last.toFloat())
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BrowserIcon(R.drawable.ic_text_fields, null)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("${state.value.roundToInt()} %", style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            state = state,
            onValueChange = { state.value = (it / ZOOM_STEP).roundToInt() * ZOOM_STEP.toFloat() },
            modifier = Modifier.semantics { contentDescription = title },
            onValueChangeFinished = { onChange(state.value.roundToInt()) },
        )
    }
}

private const val ZOOM_STEP = 10

private val Theme.label: Int
    get() = when (this) {
        Theme.System -> R.string.theme_system
        Theme.Light -> R.string.theme_light
        Theme.Dark -> R.string.theme_dark
    }

private val ToolbarPosition.label: Int
    get() = when (this) {
        ToolbarPosition.Bottom -> R.string.toolbar_bottom
        ToolbarPosition.Top -> R.string.toolbar_top
    }
