// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.joynix28.browser.R
import io.github.joynix28.browser.notifications.Notifier
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.Shore
import io.github.joynix28.browser.ui.water.WaterState
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.ripplesIn

/** What a private tab keeps, and what it does not, in the lagoon at night. */
@Composable
fun PrivateHomePage(notifier: Notifier, onNotificationAllowed: () -> Unit, padding: PaddingValues, water: WaterState, tide: () -> Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().ripplesIn(water).testTag("home")) {
        WaterSurface(Modifier.matchParentSize(), water, { Shore(lerp(1.16f, Shore.AboveAll.line, tide()), isAbove = true) }, Color.Transparent)
        Column(
            Modifier.fillMaxSize().graphicsLayer { alpha = ((tide() - 0.7f) / 0.3f).coerceIn(0f, 1f) }.verticalScroll(rememberScrollState()).statusBarsPadding().padding(padding)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
        ) {
            Text(stringResource(R.string.private_title), color = Color.White, style = MaterialTheme.typography.displayMediumEmphasized)
            PrivateFact(R.drawable.ic_history, R.string.private_forgets)
            PrivateFact(R.drawable.ic_visible, R.string.private_keeps)
            CloseNotificationOffer(notifier, onNotificationAllowed)
        }
    }
}

/** Offers the notification that closes all private tabs, for as long as the browser may not show any. */
@Composable
private fun CloseNotificationOffer(notifier: Notifier, onAllowed: () -> Unit) {
    var isAllowed by remember { mutableStateOf(notifier.isAllowed) }
    LifecycleResumeEffect(Unit) {
        isAllowed = notifier.isAllowed
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        isAllowed = isGranted
        if (isGranted) onAllowed()
    }
    if (isAllowed) return
    Surface(
        onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) },
        modifier = Modifier.testTag("private_notification"),
        shape = MaterialTheme.shapes.large,
        color = Color.White.copy(alpha = 0.16f),
        contentColor = Color.White,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BrowserIcon(R.drawable.ic_notifications, null, Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.private_notification), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.private_notification_text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PrivateFact(@DrawableRes icon: Int, @StringRes text: Int) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    BrowserIcon(icon, null, Modifier.size(24.dp), LocalWater.current.shallow)
    Text(stringResource(text), color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.bodyLarge)
}
