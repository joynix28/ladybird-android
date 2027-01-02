package io.github.joynix28.browser.engine

import io.github.joynix28.browser.engine.EngineEvent.Companion.parse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

/** Each event of the engine, as HubConnection.cpp writes it. */
internal val sampleEvents = mapOf(
    "engineStarted" to """{"userAgent":"Mozilla/5.0","compatibleUserAgent":"Mozilla/5.0","isSandboxDisabled":true,"paintsWithGpu":false}""",
    "engineFailed" to """{"reason":"No reason"}""",
    "engineStopped" to "{}",
    "tabCreated" to """{"request":3,"view":7,"state":{"url":"https://example.com/","title":"Example"}}""",
    "tabOpened" to """{"view":7,"sourceView":5,"activate":true,"isPrivate":true,"state":{"url":"about:blank"}}""",
    "openUrls" to """{"urls":["https://a.example/","https://b.example/"],"sourceView":7,"activate":true,"isPrivate":false}""",
    "openNavigation" to """{"url":"https://a.example/","navigation":"id","sourceView":7,"activate":true,"isPrivate":true}""",
    "tabActivated" to """{"view":7}""",
    "tabClosed" to """{"view":7}""",
    "tabChanged" to """{"view":7,"state":{"url":"https://example.com/","isLoading":true,"zoomLevel":1.5,"indicators":[0,3],
        "permissions":[{"name":"camera","decision":0,"isRequested":true}]}}""",
    "iconChanged" to """{"view":7,"icon":"aWNvbg=="}""",
    "pageVisited" to """{"view":7,"url":"https://example.com/","title":"Example","isReload":true}""",
    "pageTitleChanged" to """{"view":7,"url":"https://example.com/","title":"Example"}""",
    "loadFinished" to """{"view":7,"url":"https://example.com/"}""",
    "pageCrashed" to """{"view":7,"ranOutOfMemory":true}""",
    "inputMethodChanged" to """{"view":7,"isEnabled":true,"isSensitive":true,"mode":"email","cursor":3,"anchor":1,
        "textBefore":"abc","textAfter":"def"}""",
    "findResult" to """{"view":7,"current":2,"total":9}""",
    "wakeLockChanged" to """{"view":7,"isHeld":true}""",
    "fullscreenChanged" to """{"view":7,"isFullscreen":true}""",
    "validationMessage" to """{"view":7,"x":10,"y":20,"message":"Fill out this field"}""",
    "contextMenu" to """{"view":7,"menu":4,"x":10,"y":20,"linkUrl":"https://example.com/","hasSelection":false,
        "media":{"isVideo":true,"isPlaying":true}}""",
    "colorPicker" to """{"view":7,"picker":2,"color":16711680}""",
    "colorPickerWithdrawn" to """{"view":7}""",
    "accessibilityTree" to """{"view":7,"nodes":[{"id":1,"parent":-1,"children":[2],"role":"document"},
        {"id":2,"parent":1,"children":[],"role":"button","name":"Send","isClickable":true}]}""",
    "accessibilityTreeChanged" to """{"view":7}""",
    "accessibilityFocusChanged" to """{"view":7,"node":12}""",
    "question" to """{"id":5,"view":7,"question":"confirm","origin":"https://example.com","message":"Sure?"}""",
    "questionWithdrawn" to """{"id":5}""",
    "clipboardSet" to """{"text":"copied","html":"<b>copied</b>"}""",
    "downloadChanged" to """{"id":9,"url":"https://example.com/file.pdf","destination":"/data/downloads/file.pdf",
        "status":"inProgress","downloadedSize":50,"totalSize":200,"canResume":true}""",
    "downloadRemoved" to """{"id":9}""",
    "notificationShown" to """{"id":3,"replaces":2,"title":"News","body":"Something happened","site":"example.com"}""",
    "notificationClosed" to """{"id":3}""",
    "mediaSessionChanged" to """{"session":{"title":"Song","artist":"Singer","playbackState":2,"duration":180.5,"position":3.25,
        "playbackRate":1,"actions":[0,1,8]}}""",
    "positionWatchStarted" to """{"watch":1}""",
    "positionWatchStopped" to """{"watch":1}""",
    "searchSuggestions" to """{"request":8,"body":"[]"}""",
    "snapshotTaken" to """{"view":7,"path":"/data/cache/7.jpg"}""",
    "pageEdgesChanged" to """{"view":7,"top":-1,"bottom":-16777216}""",
    "autofillFieldEntered" to """{"view":7,"origin":"https://example.com","field":"username"}""",
    "autofillFieldsSubmitted" to """{"view":7,"origin":"https://example.com","fields":["username","current-password"],
        "values":["ada","secret"]}""",
    "manifestFound" to """{"view":7,"url":"https://example.com/app.webmanifest"}""",
    "passkeyPromptDismissed" to """{"view":7}""",
    "error" to """{"message":"Something went wrong"}""",
)

private fun sample(name: String): JsonObject =
    JsonObject(mapOf<String, JsonElement>("event" to JsonPrimitive(name)) + json(sampleEvents.getValue(name)))

/**
 * What the engine sends comes from processes that read pages. Whatever a page makes them send, the application must not
 * stop because of it.
 */
@RunWith(Parameterized::class)
class EngineEventRobustnessTest(private val name: String) {
    @Test
    fun `the event is understood`() = assertNotNull(parse(sample(name)))

    @Test
    fun `an event without any of its members does no harm`() {
        parse(json("""{"event":"$name"}"""))
    }

    @Test
    fun `an event without one of its members does no harm`() {
        val event = sample(name)
        event.keys.forEach { parse(JsonObject(event - it)) }
    }

    @Test
    fun `members of other types do no harm`() {
        val event = sample(name)
        for (key in event.keys - "event") {
            for (value in otherValues) parse(JsonObject(event + (key to value)))
        }
    }

    @Test
    fun `members of members of other types do no harm`() {
        val event = sample(name)
        for ((key, member) in event) {
            val nested = member as? JsonObject ?: continue
            for (nestedKey in nested.keys) {
                for (value in otherValues) parse(JsonObject(event + (key to JsonObject(nested + (nestedKey to value)))))
            }
        }
    }

    companion object {
        private val otherValues: List<JsonElement> = listOf(
            JsonNull,
            JsonPrimitive(true),
            JsonPrimitive(-1),
            JsonPrimitive(Long.MAX_VALUE),
            JsonPrimitive(1e300),
            JsonPrimitive(""),
            JsonPrimitive("text"),
            JsonArray(emptyList()),
            JsonArray(listOf(JsonNull, JsonPrimitive("text"), JsonPrimitive(99), JsonObject(emptyMap()))),
            JsonObject(emptyMap()),
            JsonObject(mapOf("id" to JsonPrimitive("text"))),
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun names(): List<String> = sampleEvents.keys.toList()
    }
}

class EngineEventTest {
    private inline fun <reified T : EngineEvent> parsed(name: String): T = parse(sample(name)) as T

    private fun question(text: String): Question? =
        (parse(json("""{"event":"question","id":5,"view":7,$text}""")) as EngineEvent.QuestionAsked?)?.question

    @Test
    fun `unknown events are left alone`() {
        assertNull(parse(json("""{"event":"somethingNew","view":1}""")))
        assertNull(parse(json("{}")))
        assertNull(parse(json("""{"event":5}""")))
    }

    @Test
    fun `the place of a node is counted from the corner of the page`() {
        val event = parse(
            json(
                """{"event":"accessibilityTree","view":7,"nodes":[
                    {"id":1,"parent":-1,"role":"document","x":0,"y":0,"width":411,"height":800},
                    {"id":2,"parent":1,"role":"group","x":24,"y":50,"width":300,"height":100},
                    {"id":3,"parent":2,"role":"generic"},
                    {"id":4,"parent":3,"role":"button","x":10,"y":-5,"width":80,"height":40}]}""",
            ),
        ) as EngineEvent.AccessibilityTree
        assertEquals(listOf(0 to 0, 24 to 50, 0 to 0, 34 to 45), event.nodes.map { it.x to it.y })
    }

    @Test
    fun `the state of a page is read`() {
        val page = parsed<EngineEvent.TabChanged>("tabChanged").state
        assertEquals("https://example.com/", page.url)
        assertTrue(page.isLoading)
        assertEquals(1.5, page.zoomLevel, 0.0)
        assertEquals(setOf(PageState.Indicator.PlayingAudio, PageState.Indicator.UsingCamera), page.indicators)
        assertEquals(
            listOf(SitePermission(Permission.Camera, PermissionDecision.Allow, isRequested = true)),
            page.permissions,
        )
    }

    @Test
    fun `a tab that could not be made has no view`() {
        val event = parse(json("""{"event":"tabCreated","request":3}""")) as EngineEvent.TabCreated
        assertEquals(3L, event.request)
        assertNull(event.viewId)
    }

    @Test
    fun `a field of a page is read`() {
        val state = parsed<EngineEvent.InputMethodChanged>("inputMethodChanged").state
        assertEquals(InputMethodState(true, true, InputMethodState.Mode.Email, 3, 1, "abc", "def"), state)
    }

    @Test
    fun `text that is not selected is left out of the menu`() {
        val menu = { selection: Boolean ->
            val event = """{"event":"contextMenu","view":7,"menu":1,"selectedText":"word","hasSelection":$selection}"""
            (parse(json(event)) as EngineEvent.ContextMenuRequested).menu
        }
        assertNull(menu(false).selectedText)
        assertTrue(menu(false).isEmpty)
        assertEquals("word", menu(true).selectedText)
    }

    @Test
    fun `how far a download is, is known only with its size`() {
        val download = parsed<EngineEvent.DownloadChanged>("downloadChanged").download
        assertEquals(0.25f, download.progress)
        assertEquals("file.pdf", download.fileName)
        assertNull(download.copy(totalSize = null).progress)
        assertNull(download.copy(totalSize = 0).progress)
        assertEquals(1f, download.copy(downloadedSize = 500).progress)
    }

    @Test
    fun `a download whose status is unknown is left alone`() {
        assertNull(parse(json("""{"event":"downloadChanged","id":1,"status":"somethingNew"}""")))
    }

    @Test
    fun `what a page plays is read`() {
        val session = parsed<EngineEvent.MediaSessionChanged>("mediaSessionChanged").session!!
        assertEquals(MediaSessionState.Playback.Playing, session.playback)
        assertEquals(
            setOf(MediaSessionState.Action.Play, MediaSessionState.Action.Pause, MediaSessionState.Action.SeekTo),
            session.actions,
        )
        assertNull((parse(json("""{"event":"mediaSessionChanged"}""")) as EngineEvent.MediaSessionChanged).session)
    }

    @Test
    fun `the questions of a page are read`() {
        val origin = "https://example.com"
        assertEquals(Question.Alert(5, 7, origin, "Hi"), question(""""question":"alert","origin":"$origin","message":"Hi""""))
        assertEquals(
            Question.Prompt(5, 7, origin, "Name?", "Me"),
            question(""""question":"prompt","origin":"$origin","message":"Name?","defaultValue":"Me""""),
        )
        assertEquals(Question.LeavePage(5, 7), question(""""question":"leavePage""""))
        assertEquals(Question.SignIn(5, 7, "https://a.example/"), question(""""question":"signIn","url":"https://a.example/""""))
        assertEquals(
            Question.AskPermission(5, 7, Permission.Location, origin, isDeniedBySystem = false),
            question(""""question":"permission","permission":"geolocation","origin":"$origin""""),
        )
        assertEquals(
            Question.PickFiles(5, 7, listOf("image/*", ".pdf"), allowsMultiple = true),
            question(""""question":"files","types":["image/*",".pdf"],"allowsMultiple":true"""),
        )
        assertEquals(
            Question.Select(5, 7, listOf(SelectItem(1, "One", true, false, "Numbers", false))),
            question(""""question":"select","items":[{"id":1,"label":"One","isSelected":true,"group":"Numbers"}]"""),
        )
    }

    @Test
    fun `questions that the application does not know are left alone`() {
        assertNull(question(""""question":"somethingNew""""))
        assertNull(question(""""question":"permission","permission":"somethingNew""""))
    }
}
