package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import kotlinx.coroutines.launch

private data class Step(val icon: Int, val shape: @Composable () -> Shape, val title: Int, val text: Int)

private val steps = listOf(
    Step(R.drawable.ic_globe, { MaterialShapes.Cookie12Sided.toShape() }, R.string.welcome_engine_title, R.string.welcome_engine_text),
    Step(R.drawable.ic_toolbar, { MaterialShapes.Pill.toShape() }, R.string.welcome_toolbar_title, R.string.welcome_toolbar_text),
    Step(R.drawable.ic_tab, { MaterialShapes.Clover4Leaf.toShape() }, R.string.welcome_tabs_title, R.string.welcome_tabs_text),
    Step(R.drawable.ic_reader, { MaterialShapes.Sunny.toShape() }, R.string.welcome_reading_title, R.string.welcome_reading_text),
    Step(R.drawable.ic_shield, { MaterialShapes.Cookie9Sided.toShape() }, R.string.welcome_privacy_title, R.string.welcome_privacy_text),
)

/** Shows how the browser is used, the first time and whenever the user asks for it again. */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val pagerState = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == steps.lastIndex

    BackHandler {
        if (pagerState.currentPage == 0) onDone() else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }
    Surface(Modifier.fillMaxSize().testTag("welcome"), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.safeDrawingPadding().padding(24.dp)) {
            HorizontalPager(pagerState, Modifier.weight(1f)) { page -> StepPage(steps[page]) }
            val position = stringResource(R.string.welcome_position, pagerState.currentPage + 1, steps.size)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp).semantics { contentDescription = position },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                steps.indices.forEach { index ->
                    val isCurrent = index == pagerState.currentPage
                    Box(
                        Modifier.height(8.dp).width(if (isCurrent) 28.dp else 8.dp).clip(CircleShape).background(
                            if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDone, Modifier.testTag("welcome_skip")) {
                    if (!isLast) Text(stringResource(R.string.welcome_skip))
                }
                Button(
                    onClick = {
                        if (isLast) onDone() else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    },
                ) { Text(stringResource(if (isLast) R.string.welcome_done else R.string.action_next)) }
            }
        }
    }
}

@Composable
private fun StepPage(step: Step) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
) {
    Box(
        Modifier.size(180.dp).clip(step.shape()).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        BrowserIcon(step.icon, null, Modifier.size(72.dp), MaterialTheme.colorScheme.onPrimaryContainer)
    }
    Text(
        stringResource(step.title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineLargeEmphasized,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(step.text),
        Modifier.widthIn(max = 480.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
