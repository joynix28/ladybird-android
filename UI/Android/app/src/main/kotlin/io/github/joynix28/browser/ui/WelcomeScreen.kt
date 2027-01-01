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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.R
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.pages.SearchEngineIcons
import io.github.joynix28.browser.settings.Backdrop
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.LookPreset
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.ui.theme.SmoothCornerShape
import kotlinx.coroutines.launch

private enum class Step { Hello, Look, Search, Protection, Permissions, Ready }

/** Has the user arrange the browser the first time, and whenever the user asks for it again. */
@Composable
fun WelcomeScreen(
    settings: BrowserSettings,
    searchEngineIcons: SearchEngineIcons?,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onDone: () -> Unit,
) {
    val pagerState = rememberPagerState { Step.entries.size }
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == Step.entries.lastIndex

    fun goTo(page: Int) {
        scope.launch { pagerState.animateScrollToPage(page) }
    }

    BackHandler { if (pagerState.currentPage == 0) onDone() else goTo(pagerState.currentPage - 1) }
    Surface(Modifier.fillMaxSize().testTag("welcome"), color = MaterialTheme.colorScheme.surface) {
        BackdropCanvas(Backdrop.Aurora, Modifier.fillMaxSize())
        Column(Modifier.safeDrawingPadding()) {
            HorizontalPager(pagerState, Modifier.weight(1f)) { page ->
                when (Step.entries[page]) {
                    Step.Hello -> HelloPage()
                    Step.Look -> LookPage(settings, onChange)
                    Step.Search -> StepPage(R.string.welcome_search_title, R.string.welcome_search_text, scrolls = false) {
                        SearchEngineList(settings, searchEngineIcons, onChange, Modifier.weight(1f))
                    }
                    Step.Protection -> ProtectionPage(settings.protection) { change ->
                        onChange { it.copy(protection = change(it.protection)) }
                    }
                    Step.Permissions -> PermissionsPage()
                    Step.Ready -> ReadyPage()
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = onDone, Modifier.testTag("welcome_skip")) {
                        if (!isLast) Text(stringResource(R.string.welcome_skip))
                    }
                }
                Dots(pagerState.currentPage)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Button(onClick = { if (isLast) onDone() else goTo(pagerState.currentPage + 1) }, Modifier.testTag("welcome_next")) {
                        Text(stringResource(if (isLast) R.string.welcome_done else R.string.action_next))
                    }
                }
            }
        }
    }
}

@Composable
private fun Dots(current: Int) {
    val position = stringResource(R.string.welcome_position, current + 1, Step.entries.size)
    Row(Modifier.semantics { contentDescription = position }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Step.entries.indices.forEach { index ->
            val width by animateDpAsState(if (index == current) 22.dp else 7.dp, label = "dot")
            Box(
                Modifier.height(7.dp).width(width).clip(CircleShape).background(
                    if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            )
        }
    }
}

@Composable
private fun StepPage(@StringRes title: Int, @StringRes text: Int, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
        Text(
            stringResource(title),
            Modifier.padding(start = 24.dp, end = 24.dp, top = 40.dp).semantics { heading() },
            style = MaterialTheme.typography.displaySmallEmphasized,
        )
        Text(
            stringResource(text),
            Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }

@Composable
private fun HelloPage() = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
) {
    Icon(
        painterResource(R.drawable.ic_launcher_foreground),
        contentDescription = null,
        modifier = Modifier.size(104.dp).background(MaterialTheme.colorScheme.primaryContainer, SmoothCornerShape(30.dp)),
        tint = Color.Unspecified,
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.welcome_title, stringResource(R.string.app_name)),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.displayMediumEmphasized,
        )
        Text(
            stringResource(R.string.welcome_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Promise(R.drawable.ic_globe, MenuTint.Blue, R.string.welcome_engine_title, R.string.welcome_engine_text)
        Promise(R.drawable.ic_shield, MenuTint.Indigo, R.string.welcome_privacy_title, R.string.welcome_privacy_text)
        Promise(R.drawable.ic_brush, MenuTint.Pink, R.string.welcome_look_title, R.string.welcome_look_text)
    }
}

@Composable
private fun Promise(icon: Int, tint: MenuTint, @StringRes title: Int, @StringRes text: Int) = Row(
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Box(Modifier.size(42.dp).background(tint.brush, SmoothCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        BrowserIcon(icon, null, Modifier.size(24.dp), Color.White)
    }
    Column(Modifier.weight(1f)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMediumEmphasized)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LookPage(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) =
    StepPage(R.string.welcome_style_title, R.string.welcome_style_text) {
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(LookPreset.entries, key = LookPreset::name) { preset ->
                val isChosen = settings.look == preset.look
                val shape = MaterialTheme.shapes.extraLarge

                fun choose() = onChange { it.copy(look = preset.look) }

                Column(
                    Modifier.clip(shape).background(if (isChosen) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable(onClick = ::choose).padding(10.dp).testTag("style_${preset.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BrowserPreview(settings.copy(look = preset.look), StudioPart.Themes, 168.dp, isAnimated = false, onClick = ::choose)
                    Text(stringResource(preset.label), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 8.dp)) {
            ChoiceChips(
                title = stringResource(R.string.settings_theme),
                choices = Theme.entries,
                chosen = settings.theme,
                label = { stringResource(it.label) },
                onChoose = { theme -> onChange { it.copy(theme = theme) } },
            )
        }
    }

@Composable
private fun ProtectionPage(protection: Protection, onChange: ((Protection) -> Protection) -> Unit) =
    StepPage(R.string.welcome_protection_title, R.string.welcome_protection_text) {
        Box(Modifier.padding(horizontal = 8.dp)) {
            LevelChoice(protection) { level -> onChange { it.copy(shields = level.shields, lists = emptyMap()) } }
        }
        ShieldTiles(protection.shields) { shield, isUp -> onChange { it.withShield(shield, isUp) } }
    }

/** What the system lets the browser do. Sites still have to ask for it one by one. */
@Composable
private fun PermissionsPage() = StepPage(R.string.welcome_permissions_title, R.string.welcome_permissions_text) {
    RowGroup {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SystemPermission(
                R.drawable.ic_notification,
                R.string.permission_notifications,
                R.string.welcome_notifications,
                listOf(Manifest.permission.POST_NOTIFICATIONS),
            )
        }
        SystemPermission(R.drawable.ic_videocam, R.string.permission_camera, R.string.welcome_camera, listOf(Manifest.permission.CAMERA))
        SystemPermission(R.drawable.ic_mic, R.string.permission_microphone, R.string.welcome_microphone, listOf(Manifest.permission.RECORD_AUDIO))
        SystemPermission(
            R.drawable.ic_location,
            R.string.permission_location,
            R.string.welcome_location,
            LocationSource.PERMISSIONS.toList(),
        )
    }
}

@Composable
private fun SystemPermission(icon: Int, @StringRes title: Int, @StringRes text: Int, permissions: List<String>) {
    val context = LocalContext.current
    var isGranted by remember { mutableStateOf(permissions.any(context::isGranted)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        isGranted = permissions.any(context::isGranted)
    }
    ListRow(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(text)) },
        leadingContent = { BrowserIcon(icon, null) },
        trailingContent = {
            if (isGranted) {
                BrowserIcon(R.drawable.ic_check, stringResource(R.string.welcome_allowed), tint = MaterialTheme.colorScheme.primary)
            } else {
                FilledTonalButton(onClick = { launcher.launch(permissions.toTypedArray()) }) { Text(stringResource(R.string.permission_allow)) }
            }
        },
    )
}

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun ReadyPage() = StepPage(R.string.welcome_ready_title, R.string.welcome_ready_text) {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
    }
    if (roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
        Button(
            onClick = { requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) },
            Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(56.dp),
            enabled = !isDefault,
        ) {
            Text(
                stringResource(if (isDefault) R.string.settings_default_browser_done else R.string.settings_default_browser),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Promise(R.drawable.ic_cards, MenuTint.Teal, R.string.tip_swipe_title, R.string.tip_swipe_text)
        Promise(R.drawable.ic_refresh, MenuTint.Green, R.string.tip_pull_title, R.string.tip_pull_text)
        Promise(R.drawable.ic_lock, MenuTint.Orange, R.string.tip_lock_title, R.string.tip_lock_text)
        Promise(R.drawable.ic_block, MenuTint.Violet, R.string.tip_block_title, R.string.tip_block_text)
    }
}
