package io.github.joynix28.browser.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.R
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.notifications.NotificationChannels
import io.github.joynix28.browser.privacy.LockDelay
import io.github.joynix28.browser.privacy.LockKind
import io.github.joynix28.browser.privacy.PinVault
import io.github.joynix28.browser.privacy.PrivateLock
import io.github.joynix28.browser.privacy.PrivateLockSettings
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.SecureRandom

/** What is in front of private tabs until the user proves to be the user. */
@Composable
fun PrivateLockScreen(settings: PrivateLockSettings, lock: PrivateLock, onLeave: () -> Unit, onCloseTabs: () -> Unit, modifier: Modifier = Modifier) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val water = rememberWaterState()
    val title = stringResource(R.string.lock_title)
    val useCode = stringResource(R.string.lock_use_code)
    val takesFingerprint = settings.kind == LockKind.Pin && settings.takesFingerprint && activity != null && remember { UserVerifier.hasBiometrics(activity) }
    var isAsking by remember { mutableStateOf(false) }

    fun ask() {
        if (activity == null || isAsking) return
        isAsking = true
        scope.launch {
            val isUser = if (settings.kind == LockKind.Phone) {
                UserVerifier.confirm(activity, title)
            } else {
                UserVerifier.confirmWithBiometrics(activity, title, useCode)
            }
            isAsking = false
            if (isUser) lock.unlock()
        }
    }

    LaunchedEffect(Unit) { if (settings.kind == LockKind.Phone || takesFingerprint) ask() }
    // What is behind this is not to be touched either.
    BackHandler(onBack = onLeave)
    Box(modifier.fillMaxSize().ripplesIn(water).testTag("private_lock")) {
        WaterSurface(Modifier.matchParentSize(), water)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BrowserIcon(R.drawable.ic_lock, null, Modifier.size(40.dp), Color.White)
                Text(
                    title,
                    Modifier.semantics { heading() },
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.displaySmallEmphasized,
                )
            }
            when (settings.kind) {
                LockKind.Pin -> PinEntry(settings, lock, onGiveUp = onCloseTabs, onFingerprint = ::ask.takeIf { takesFingerprint })
                else -> MainButton(::ask, modifier = Modifier.fillMaxWidth().height(58.dp).testTag("lock_open")) {
                    Text(stringResource(R.string.lock_open), style = MaterialTheme.typography.titleMedium)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                val colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                TextButton(onLeave, Modifier.testTag("lock_leave"), colors = colors) { Text(stringResource(R.string.lock_leave)) }
                TextButton(onCloseTabs, Modifier.testTag("lock_close"), colors = colors) { Text(stringResource(R.string.private_tabs_close)) }
            }
        }
    }
}

/** Takes the code of the browser. After a few that are wrong, it has the user wait. */
@Composable
private fun PinEntry(settings: PrivateLockSettings, lock: PrivateLock, onGiveUp: () -> Unit, onFingerprint: (() -> Unit)?) {
    var digits by remember { mutableStateOf("") }
    val wrongPins by lock.wrongPins.collectAsStateWithLifecycle()
    val secondsToWait by produceState(0L, wrongPins) {
        do {
            value = (lock.timeToNextTry + 999) / 1000
            delay(200)
        } while (value > 0)
    }
    val message = when {
        secondsToWait > 0 -> stringResource(R.string.lock_wait, secondsToWait)
        wrongPins > 0 && settings.closesAfterWrongPins -> stringResource(R.string.lock_wrong_left, PrivateLock.MAXIMUM_WRONG_PINS - wrongPins)
        wrongPins > 0 -> stringResource(R.string.lock_wrong)
        else -> null
    }
    PinPad(
        digits = digits,
        onChange = { digits = it },
        onDone = {
            if (lock.tryPin(digits) == PrivateLock.Outcome.GiveUp) onGiveUp()
            digits = ""
        },
        color = Color.White,
        isEnabled = secondsToWait == 0L,
        isShuffled = settings.shufflesKeys,
        message = message,
        onFingerprint = onFingerprint,
    )
}

/** Keys for a code of digits, with a drop for each digit that is there so far. */
@Composable
fun PinPad(
    digits: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    isShuffled: Boolean = false,
    message: String? = null,
    onFingerprint: (() -> Unit)? = null,
) {
    val keys = rememberSaveable(isShuffled) { ('0'..'9').toList().let { if (isShuffled) it.shuffled(SecureRandom()) else it.drop(1) + '0' }.joinToString("") }
    val count = pluralStringResource(R.plurals.lock_digits, digits.length, digits.length)
    Column(modifier.widthIn(max = 360.dp).testTag("pin_pad"), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.height(28.dp).semantics { contentDescription = count },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { repeat(digits.length) { Box(Modifier.size(14.dp).background(color, CircleShape)) } }
        Text(
            message.orEmpty(),
            Modifier.heightIn(min = 44.dp).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = color,
            style = MaterialTheme.typography.bodyLargeEmphasized,
        )
        fun type(digit: Char) {
            if (digits.length < PinVault.LENGTHS.last) onChange(digits + digit)
        }
        keys.dropLast(1).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { digit -> PinKey(color, isEnabled, "pin_$digit", { type(digit) }) { PinDigit(digit) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (onFingerprint != null && digits.isEmpty()) {
                PinKey(color, true, "pin_fingerprint", onFingerprint) { BrowserIcon(R.drawable.ic_fingerprint, stringResource(R.string.lock_fingerprint)) }
            } else {
                PinKey(color, isEnabled && digits.isNotEmpty(), "pin_delete", { onChange(digits.dropLast(1)) }) {
                    BrowserIcon(R.drawable.ic_backspace, stringResource(R.string.action_delete))
                }
            }
            PinKey(color, isEnabled, "pin_${keys.last()}", { type(keys.last()) }) { PinDigit(keys.last()) }
            PinKey(color, isEnabled && digits.length in PinVault.LENGTHS, "pin_done", onDone) {
                BrowserIcon(R.drawable.ic_check, stringResource(R.string.action_ok))
            }
        }
    }
}

@Composable
private fun PinDigit(digit: Char) = Text(digit.toString(), style = MaterialTheme.typography.headlineMediumEmphasized)

@Composable
private fun PinKey(color: Color, isEnabled: Boolean, tag: String, onPress: () -> Unit, content: @Composable () -> Unit) = FilledIconButton(
    onClick = onPress,
    modifier = Modifier.padding(5.dp).size(68.dp).testTag(tag),
    enabled = isEnabled,
    shapes = IconButtonDefaults.shapes(),
    colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = color.copy(alpha = 0.14f),
        contentColor = color,
        disabledContainerColor = color.copy(alpha = 0.06f),
        disabledContentColor = color.copy(alpha = 0.4f),
    ),
    content = content,
)

/** What keeps others out of private tabs, and when. */
@Composable
fun PrivateTabSettings(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val lock = settings.privateLock
    val title = stringResource(R.string.lock_change_title)
    /** What is to be done once the user proves to be the user. */
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    fun change(change: (PrivateLockSettings) -> PrivateLockSettings) = actions.change { it.copy(privateLock = change(it.privateLock)) }

    /** Whoever has the phone in hand for a moment cannot take the lock away. */
    fun asUser(action: () -> Unit) {
        when (lock.kind) {
            LockKind.None -> action()
            LockKind.Pin -> waiting = action
            LockKind.Phone -> if (activity != null) scope.launch { if (UserVerifier.confirm(activity, title)) action() }
        }
    }

    ListPage(stringResource(R.string.settings_private), actions::goBack) {
        title(R.string.lock_kind)
        item {
            RadioRow(stringResource(R.string.lock_none), lock.kind == LockKind.None, {
                asUser { actions.change { it.copy(privateLock = it.privateLock.copy(kind = LockKind.None), privatePin = null) } }
            })
        }
        if (UserVerifier.canVerify(context)) {
            item {
                RadioRow(
                    stringResource(R.string.lock_phone),
                    lock.kind == LockKind.Phone,
                    { asUser { actions.change { it.copy(privateLock = it.privateLock.copy(kind = LockKind.Phone), privatePin = null) } } },
                    detail = stringResource(R.string.lock_phone_text),
                    leading = { BrowserIcon(R.drawable.ic_fingerprint, null) },
                )
            }
        }
        item {
            RadioRow(
                stringResource(R.string.lock_pin),
                lock.kind == LockKind.Pin,
                { asUser { isChoosing = true } },
                Modifier.testTag("lock_pin"),
                detail = stringResource(if (lock.kind == LockKind.Pin) R.string.lock_pin_change else R.string.lock_pin_text),
                leading = { BrowserIcon(R.drawable.ic_key, null) },
            )
        }
        if (lock.kind != LockKind.None) {
            title(R.string.lock_when)
            items(LockDelay.entries) { delay ->
                RadioRow(stringResource(delay.label), lock.delay == delay, { asUser { change { it.copy(delay = delay) } } })
            }
        }
        if (lock.kind == LockKind.Pin) {
            title(R.string.lock_code)
            if (UserVerifier.hasBiometrics(context)) {
                item {
                    SwitchRow(stringResource(R.string.lock_takes_fingerprint), lock.takesFingerprint, { isOn ->
                        asUser { change { it.copy(takesFingerprint = isOn) } }
                    })
                }
            }
            item {
                SwitchRow(
                    stringResource(R.string.lock_shuffle),
                    lock.shufflesKeys,
                    { isOn -> change { it.copy(shufflesKeys = isOn) } },
                    detail = stringResource(R.string.lock_shuffle_text),
                )
            }
            item {
                SwitchRow(stringResource(R.string.lock_give_up, PrivateLock.MAXIMUM_WRONG_PINS), lock.closesAfterWrongPins, { isOn ->
                    asUser { change { it.copy(closesAfterWrongPins = isOn) } }
                })
            }
        }
        title(R.string.private_screen)
        item {
            SwitchRow(
                stringResource(R.string.tabs_hide_private),
                settings.hidesPrivateTabsInRecents,
                { isOn -> actions.change { it.copy(hidesPrivateTabsInRecents = isOn) } },
                detail = stringResource(R.string.tabs_hide_private_text),
            )
        }
        item {
            ChoiceRow(
                stringResource(R.string.private_notification),
                icon = R.drawable.ic_notifications,
                detail = stringResource(R.string.private_notification_text),
            ) {
                context.openSettings(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS) {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.PRIVATE_TABS)
                }
            }
        }
    }
    val pin = settings.privatePin
    if (waiting != null && pin != null) {
        CheckPinSheet(pin, onDismiss = { waiting = null }) {
            val action = waiting
            waiting = null
            action?.invoke()
        }
    }
    if (isChoosing) {
        ChoosePinSheet(onDismiss = { isChoosing = false }) { sealed ->
            actions.change { it.copy(privateLock = it.privateLock.copy(kind = LockKind.Pin), privatePin = sealed) }
            isChoosing = false
        }
    }
}

@get:StringRes
private val LockDelay.label: Int
    get() = when (this) {
        LockDelay.AtOnce -> R.string.lock_at_once
        LockDelay.OneMinute -> R.string.lock_one_minute
        LockDelay.FiveMinutes -> R.string.lock_five_minutes
        LockDelay.ScreenOff -> R.string.lock_screen_off
    }

@Composable
private fun CheckPinSheet(pin: String, onDismiss: () -> Unit, onRight: () -> Unit) {
    // NB: This counts for itself, as the private tabs may be open at the moment.
    val lock = remember(pin) { PrivateLock({ PrivateLockSettings(LockKind.Pin) }, { pin }) }
    BrowserSheet(onDismiss) {
        PinTitle(R.string.lock_current_code)
        var digits by remember { mutableStateOf("") }
        var isWrong by remember { mutableStateOf(false) }
        PinPad(
            digits,
            { digits = it },
            {
                if (lock.tryPin(digits) == PrivateLock.Outcome.Open) onRight() else isWrong = true
                digits = ""
            },
            MaterialTheme.colorScheme.onSurface,
            Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp),
            message = if (isWrong) stringResource(R.string.lock_wrong) else null,
        )
    }
}

/** Has the user choose a code, and type it once more to be sure of it. */
@Composable
private fun ChoosePinSheet(onDismiss: () -> Unit, onChosen: (sealed: String) -> Unit) = BrowserSheet(onDismiss) {
    var first by remember { mutableStateOf<String?>(null) }
    var digits by remember { mutableStateOf("") }
    var differs by remember { mutableStateOf(false) }
    PinTitle(if (first == null) R.string.lock_choose_code else R.string.lock_repeat_code)
    PinPad(
        digits,
        { digits = it },
        {
            val chosen = first
            when (chosen) {
                null -> {
                    first = digits
                    differs = false
                }
                digits -> onChosen(PinVault().seal(digits))
                else -> {
                    first = null
                    differs = true
                }
            }
            digits = ""
        },
        MaterialTheme.colorScheme.onSurface,
        Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp),
        message = stringResource(if (differs) R.string.lock_codes_differ else R.string.lock_code_length, PinVault.LENGTHS.first, PinVault.LENGTHS.last),
    )
}

@Composable
private fun PinTitle(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.headlineSmallEmphasized,
)
