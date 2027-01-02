// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.reader.ArticleSpeaker
import io.github.joynix28.browser.reader.ReaderArticle
import io.github.joynix28.browser.reader.ReaderArticle.Block
import io.github.joynix28.browser.reader.ReaderArticle.Span
import io.github.joynix28.browser.reader.ReaderFont
import io.github.joynix28.browser.reader.ReaderLook
import io.github.joynix28.browser.reader.ReaderPaper
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LegibleFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
fun ReaderScreen(browser: Browser, tab: Tab, startsSpeaking: Boolean, onOpen: (String) -> Unit, onBack: () -> Unit) {
    var state by remember(tab.id) { mutableStateOf<ReaderState>(ReaderState.Loading) }
    val settings by browser.settings.collectAsStateWithLifecycle()
    val look = settings?.reader ?: ReaderLook()
    var isChangingLook by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val speaker = remember(context) { ArticleSpeaker(context) }
    DisposableEffect(speaker) { onDispose(speaker::close) }

    LaunchedEffect(tab.id, tab.viewId, tab.page.isLoading) { state = read(browser, tab) }
    LaunchedEffect(startsSpeaking, state is ReaderState.Ready) {
        if (startsSpeaking) (state as? ReaderState.Ready)?.let { speaker.speak(it.article) }
    }

    val colors = when (look.paper) {
        ReaderPaper.Browser -> ReaderColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
        ReaderPaper.Light -> ReaderColors(Color(0xFFFFFFFF), Color(0xFF1B1C1C), Color(0xFF0B6B4B))
        ReaderPaper.Sepia -> ReaderColors(Color(0xFFF3E9D2), Color(0xFF3B2F20), Color(0xFF7A4A12))
        ReaderPaper.Dark -> ReaderColors(Color(0xFF1A1C1C), Color(0xFFDADCDB), Color(0xFF7FD6B2))
        ReaderPaper.Black -> ReaderColors(Color.Black, Color(0xFFC9CBCA), Color(0xFF7FD6B2))
    }
    val article = (state as? ReaderState.Ready)?.article
    Scaffold(
        containerColor = colors.paper,
        contentColor = colors.text,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onBack, Modifier.testTag("back")) { BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back)) }
                },
                actions = {
                    if (article != null) {
                        IconButton({ if (speaker.isSpeaking) speaker.stop() else speaker.speak(article) }, Modifier.testTag("reader_listen")) {
                            BrowserIcon(
                                if (speaker.isSpeaking) R.drawable.ic_stop else R.drawable.ic_listen,
                                stringResource(if (speaker.isSpeaking) R.string.reader_stop else R.string.reader_listen),
                            )
                        }
                        IconButton({ isChangingLook = true }, Modifier.testTag("reader_look")) {
                            BrowserIcon(R.drawable.ic_format_size, stringResource(R.string.reader_look))
                        }
                        IconButton({ share(context, tab.url, tab.title) }) { BrowserIcon(R.drawable.ic_share, stringResource(R.string.action_share)) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paper,
                    scrolledContainerColor = colors.paper,
                    navigationIconContentColor = colors.text,
                    actionIconContentColor = colors.text,
                ),
            )
        },
    ) { padding ->
        when (val current = state) {
            ReaderState.Loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.TopCenter) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            ReaderState.Unavailable -> EmptyPage(
                R.drawable.ic_reader,
                stringResource(R.string.reader_unavailable_title),
                stringResource(R.string.reader_unavailable_text),
                Modifier.padding(padding),
            )
            is ReaderState.Ready -> Article(current.article, tab, look, colors, speaker.block, onOpen, padding)
        }
    }
    if (isChangingLook) {
        ReaderLookSheet(look, { isChangingLook = false }) { changed -> browser.changeSettings { it.copy(reader = changed) } }
    }
}

private class ReaderColors(val paper: Color, val text: Color, val link: Color)

/**
 * Makes an article of the page.
 *
 * NB: A page that still loads may not have its text yet, so this asks again for a while until there is some.
 */
private suspend fun read(browser: Browser, tab: Tab): ReaderState {
    val viewId = tab.viewId ?: return ReaderState.Unavailable
    repeat(ATTEMPTS) { attempt ->
        val tree = withTimeoutOrNull(TIMEOUT_IN_MILLISECONDS) {
            browser.engine.events
                .onSubscription { browser.engine.commands.requestAccessibilityTree(viewId) }
                .filterIsInstance<EngineEvent.AccessibilityTree>()
                .first { it.viewId == viewId }
        }
        val article = tree?.let { withContext(Dispatchers.Default) { ReaderArticle.from(it.nodes, tab.page.title) } }
        if (article != null) return ReaderState.Ready(article)
        if (attempt < ATTEMPTS - 1) delay(TIME_BETWEEN_ATTEMPTS_IN_MILLISECONDS)
    }
    return ReaderState.Unavailable
}

private const val ATTEMPTS = 4
private const val TIME_BETWEEN_ATTEMPTS_IN_MILLISECONDS = 700L
private const val TIMEOUT_IN_MILLISECONDS = 10_000L

@Composable
private fun ReaderLookSheet(look: ReaderLook, onDismiss: () -> Unit, onChange: (ReaderLook) -> Unit) = BrowserSheet(onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        SectionTitle(stringResource(R.string.reader_size))
        Steps(look.sizePercent, ReaderLook.SIZES, { "$it %" }, R.string.reader_smaller, R.string.reader_larger) { onChange(look.copy(sizePercent = it)) }
        SectionTitle(stringResource(R.string.reader_spacing))
        Steps(look.spacingPercent, ReaderLook.SPACINGS, { "$it %" }, R.string.reader_closer, R.string.reader_wider) {
            onChange(look.copy(spacingPercent = it))
        }
        SectionTitle(stringResource(R.string.reader_font))
        ReaderFont.entries.forEach { font ->
            RadioRow(stringResource(font.label), look.font == font, { onChange(look.copy(font = font)) })
        }
        SectionTitle(stringResource(R.string.reader_paper))
        ReaderPaper.entries.forEach { paper ->
            RadioRow(stringResource(paper.label), look.paper == paper, { onChange(look.copy(paper = paper)) })
        }
    }
}

@Composable
private fun Steps(value: Int, steps: IntProgression, label: (Int) -> String, @StringRes less: Int, @StringRes more: Int, onChange: (Int) -> Unit) = Row(
    Modifier.padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton({ onChange(value - steps.step) }, enabled = value > steps.first) { BrowserIcon(R.drawable.ic_zoom_out, stringResource(less)) }
    Text(label(value), Modifier.widthIn(min = 64.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    IconButton({ onChange(value + steps.step) }, enabled = value < steps.last) { BrowserIcon(R.drawable.ic_zoom_in, stringResource(more)) }
}

@get:StringRes
private val ReaderFont.label: Int
    get() = when (this) {
        ReaderFont.Legible -> R.string.reader_font_legible
        ReaderFont.Serif -> R.string.reader_font_serif
        ReaderFont.Sans -> R.string.reader_font_sans
    }

@get:StringRes
private val ReaderPaper.label: Int
    get() = when (this) {
        ReaderPaper.Browser -> R.string.reader_paper_browser
        ReaderPaper.Light -> R.string.theme_light
        ReaderPaper.Sepia -> R.string.reader_paper_sepia
        ReaderPaper.Dark -> R.string.theme_dark
        ReaderPaper.Black -> R.string.customize_black
    }

@Composable
private fun Article(
    article: ReaderArticle,
    tab: Tab,
    look: ReaderLook,
    colors: ReaderColors,
    spokenBlock: Int?,
    onOpen: (String) -> Unit,
    padding: PaddingValues,
) {
    val family = when (look.font) {
        ReaderFont.Legible -> LegibleFont
        ReaderFont.Serif -> FontFamily.Serif
        ReaderFont.Sans -> FontFamily.SansSerif
    }
    val size = 18.sp * look.sizePercent / 100
    val body = MaterialTheme.typography.bodyLarge.copy(
        color = colors.text,
        fontFamily = family,
        fontSize = size,
        lineHeight = size * 1.5f * look.spacingPercent / 100,
        lineBreak = LineBreak.Paragraph,
    )
    val listState = rememberLazyListState()
    // The title is the first of the list.
    LaunchedEffect(spokenBlock) { if (spokenBlock != null) listState.animateScrollToItem(spokenBlock + 1) }
    SelectionContainer {
        LazyColumn(
            Modifier.fillMaxSize().testTag("article"),
            listState,
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 48.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(size.value.dp),
        ) {
            item {
                Column(Modifier.reading(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${tab.address.site}, " + pluralStringResource(R.plurals.reader_minutes, article.minutesToRead, article.minutesToRead),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text.copy(alpha = 0.7f),
                    )
                    Text(
                        article.title,
                        Modifier.semantics { heading() },
                        style = body.copy(fontSize = size * 1.55f, lineHeight = size * 1.9f, fontWeight = FontWeight.Bold),
                    )
                }
            }
            itemsIndexed(article.blocks) { index, block ->
                val mark = if (index == spokenBlock) Modifier.background(colors.link.copy(alpha = 0.14f), MaterialTheme.shapes.small) else Modifier
                Box(mark) { BlockText(block, body, size, colors, onOpen) }
            }
        }
    }
}

/** Lines that are longer than this are hard to follow from one to the next. */
private fun Modifier.reading() = fillMaxWidth().widthIn(max = 640.dp)

@Composable
private fun BlockText(block: Block, body: TextStyle, size: TextUnit, colors: ReaderColors, onOpen: (String) -> Unit) = when (block) {
    is Block.Heading -> {
        val scale = if (block.level <= 2) 1.3f else 1.15f
        Text(
            block.text,
            Modifier.reading().padding(top = 8.dp).semantics { heading() },
            style = body.copy(fontSize = size * scale, lineHeight = size * scale * 1.3f, fontWeight = FontWeight.Bold),
        )
    }
    is Block.Paragraph -> Text(annotate(block.spans, colors, onOpen), Modifier.reading(), style = body)
    is Block.ListItem -> Row(Modifier.reading().padding(start = (block.depth * 20).dp)) {
        Text(block.number?.let { "$it." } ?: "•", Modifier.width(28.dp), style = body)
        Text(annotate(block.spans, colors, onOpen), Modifier.weight(1f), style = body)
    }
    is Block.Quote -> Row(Modifier.reading().height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(colors.link))
        Text(annotate(block.spans, colors, onOpen), Modifier.padding(start = 16.dp), style = body.copy(fontStyle = FontStyle.Italic))
    }
    is Block.Code -> Text(
        block.text,
        Modifier.reading().background(colors.text.copy(alpha = 0.07f), MaterialTheme.shapes.small)
            .horizontalScroll(rememberScrollState()).padding(12.dp),
        style = body.copy(fontFamily = FontFamily.Monospace, fontSize = size * 0.85f, lineHeight = size * 1.25f),
        softWrap = false,
    )
    is Block.Picture -> Text(block.description, Modifier.reading(), style = body.copy(fontSize = size * 0.9f, color = colors.text.copy(alpha = 0.7f)))
}

@Composable
private fun annotate(spans: List<Span>, colors: ReaderColors, onOpen: (String) -> Unit): AnnotatedString {
    val linkStyle = TextLinkStyles(SpanStyle(color = colors.link, textDecoration = TextDecoration.Underline))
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
