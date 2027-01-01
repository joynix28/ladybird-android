package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.reader.ReaderArticle
import io.github.joynix28.browser.reader.ReaderArticle.Block
import io.github.joynix28.browser.reader.ReaderArticle.Span
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private sealed interface ReaderState {
    data object Loading : ReaderState

    data object Unavailable : ReaderState

    data class Ready(val article: ReaderArticle) : ReaderState
}

/** The text of a page, in the type and the size that the user reads best. */
@Composable
fun ReaderScreen(browser: Browser, tab: Tab, onOpen: (String) -> Unit, onBack: () -> Unit) {
    var state by remember(tab.id) { mutableStateOf<ReaderState>(ReaderState.Loading) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }

    LaunchedEffect(tab.id, tab.viewId) {
        val viewId = tab.viewId
        val tree = if (viewId == null) null else withTimeoutOrNull(TIMEOUT_IN_MILLISECONDS) {
            browser.engine.events
                .onSubscription { browser.engine.commands.requestAccessibilityTree(viewId) }
                .filterIsInstance<EngineEvent.AccessibilityTree>()
                .first { it.viewId == viewId }
        }
        val article = tree?.let { withContext(Dispatchers.Default) { ReaderArticle.from(it.nodes, tab.page.title) } }
        state = article?.let(ReaderState::Ready) ?: ReaderState.Unavailable
    }

    BrowserPage(
        title = stringResource(R.string.action_reader),
        onBack = onBack,
        actions = {
            IconButton(onClick = { scale = (scale - 0.1f).coerceAtLeast(0.8f) }) {
                BrowserIcon(R.drawable.ic_zoom_out, stringResource(R.string.reader_smaller))
            }
            IconButton(onClick = { scale = (scale + 0.1f).coerceAtMost(2f) }) {
                BrowserIcon(R.drawable.ic_zoom_in, stringResource(R.string.reader_larger))
            }
        },
    ) { padding ->
        when (val current = state) {
            ReaderState.Loading ->
                Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { ContainedLoadingIndicator() }
            ReaderState.Unavailable -> EmptyPage(
                R.drawable.ic_reader,
                stringResource(R.string.reader_unavailable_title),
                stringResource(R.string.reader_unavailable_text),
                Modifier.padding(padding),
            )
            is ReaderState.Ready -> Article(current.article, tab, scale, onOpen, padding)
        }
    }
}

private const val TIMEOUT_IN_MILLISECONDS = 10_000L

@Composable
private fun Article(article: ReaderArticle, tab: Tab, scale: Float, onOpen: (String) -> Unit, padding: PaddingValues) {
    val body = MaterialTheme.typography.bodyLarge.let { style ->
        style.copy(
            fontFamily = FontFamily.Serif,
            fontSize = 1.15f * scale * style.fontSize,
            lineHeight = 1.3f * scale * style.lineHeight,
            lineBreak = LineBreak.Paragraph,
        )
    }
    SelectionContainer {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 48.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Column(Modifier.reading(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        article.title,
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineLargeEmphasized,
                    )
                    Text(
                        "${tab.address.site} · " +
                            pluralStringResource(R.plurals.reader_minutes, article.minutesToRead, article.minutesToRead),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(article.blocks) { block -> BlockText(block, body, scale, onOpen) }
        }
    }
}

/** Lines that are longer than this are hard to follow from one to the next. */
private fun Modifier.reading() = fillMaxWidth().widthIn(max = 640.dp)

@Composable
private fun BlockText(block: Block, body: TextStyle, scale: Float, onOpen: (String) -> Unit) = when (block) {
    is Block.Heading -> {
        val style = if (block.level <= 2) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.titleLargeEmphasized
        Text(
            block.text,
            Modifier.reading().padding(top = 8.dp).semantics { heading() },
            style = style.copy(fontSize = scale * style.fontSize, lineHeight = scale * style.lineHeight),
        )
    }
    is Block.Paragraph -> Text(annotate(block.spans, onOpen), Modifier.reading(), style = body)
    is Block.ListItem -> Row(Modifier.reading().padding(start = (block.depth * 20).dp)) {
        Text(block.number?.let { "$it." } ?: "•", Modifier.width(28.dp), style = body)
        Text(annotate(block.spans, onOpen), Modifier.weight(1f), style = body)
    }
    is Block.Quote -> Row(Modifier.reading().height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxSize().background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small))
        Text(annotate(block.spans, onOpen), Modifier.padding(start = 16.dp), style = body.copy(fontStyle = FontStyle.Italic))
    }
    is Block.Code -> Text(
        block.text,
        Modifier
            .reading()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium)
            .horizontalScroll(rememberScrollState())
            .padding(16.dp),
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        softWrap = false,
    )
    is Block.Picture -> Row(Modifier.reading(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BrowserIcon(R.drawable.ic_image, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(block.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun annotate(spans: List<Span>, onOpen: (String) -> Unit): AnnotatedString {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    return buildAnnotatedString {
        spans.forEach { span ->
            if (span.link == null) {
                append(span.text)
            } else {
                withLink(LinkAnnotation.Clickable(span.link, linkStyle) { onOpen(span.link) }) { append(span.text) }
            }
        }
    }
}
