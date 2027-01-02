package io.github.joynix28.browser.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The commands as Engine.cpp reads them. */
@RunWith(Parameterized::class)
class EngineCommandsTest(
    private val name: String,
    private val expected: String,
    private val call: (EngineCommands) -> Unit,
) {
    @Test
    fun `the engine gets what it expects`() {
        val sent = mutableListOf<String>()
        call(EngineCommands(sent::add))
        assertEquals(listOf(Json.parseToJsonElement(expected)), sent.map(Json::parseToJsonElement))
    }

    companion object {
        private val viewport = Viewport(1080, 2000, 3.0, 120f)

        private fun case(expected: String, call: (EngineCommands) -> Unit): Array<Any> {
            val name = Json.parseToJsonElement(expected).jsonObject.getValue("command").jsonPrimitive.content
            return arrayOf(name, expected, call)
        }

        private fun ofView(name: String, call: EngineCommands.(Long) -> Unit): Array<Any> =
            case("""{"command":"$name","view":7}""") { it.call(7) }

        private fun ofId(name: String, call: EngineCommands.(Long) -> Unit): Array<Any> =
            case("""{"command":"$name","id":7}""") { it.call(7) }

        private fun answer(members: String, call: (EngineCommands) -> Unit): Array<Any> =
            case("""{"command":"answer","id":5$members}""", call)

        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun cases(): List<Array<Any>> = listOf(
            case(
                """{"command":"openTab","request":1,"width":1080,"height":2000,"devicePixelRatio":3.0,"framesPerSecond":120.0,
                    "isPrivate":true,"prefersDark":false,"url":"https://example.com/","isNewAddress":false,"window":0}""",
            ) { it.openTab(1, viewport, isPrivate = true, prefersDark = false, url = "https://example.com/") },
            case(
                """{"command":"openTab","request":1,"width":1080,"height":2000,"devicePixelRatio":3.0,"framesPerSecond":120.0,
                    "isPrivate":false,"prefersDark":true,"navigation":"id","isNewAddress":false,"window":0}""",
            ) { it.openTab(1, viewport, isPrivate = false, prefersDark = true, navigation = "id") },
            ofView("closeTab", EngineCommands::closeTab),
            case("""{"command":"showTab","view":7,"window":0}""") { it.showTab(7) },
            case("""{"command":"showTab","view":7,"window":3}""") { it.showTab(7, window = 3) },
            ofView("findManifest", EngineCommands::findManifest),
            case(
                """{"command":"fillInFields","view":7,"origin":"https://example.com","fields":["username","current-password"],
                    "values":["ada","secret"]}""",
            ) { it.fillInFields(7, "https://example.com", mapOf("username" to "ada", "current-password" to "secret")) },
            ofView("hideTab", EngineCommands::hideTab),
            ofView("goBack", EngineCommands::goBack),
            ofView("goForward", EngineCommands::goForward),
            ofView("stop", EngineCommands::stop),
            ofView("zoomIn", EngineCommands::zoomIn),
            ofView("zoomOut", EngineCommands::zoomOut),
            ofView("resetZoom", EngineCommands::resetZoom),
            ofView("toggleMute", EngineCommands::toggleMute),
            ofView("viewSource", EngineCommands::viewSource),
            ofView("exitFullscreen", EngineCommands::exitFullscreen),
            ofView("findNext", EngineCommands::findNext),
            ofView("findPrevious", EngineCommands::findPrevious),
            ofView("findEnd", EngineCommands::endFind),
            ofView("copy", EngineCommands::copy),
            ofView("cut", EngineCommands::cut),
            ofView("paste", EngineCommands::paste),
            ofView("selectAll", EngineCommands::selectAll),
            ofView("copyImage", EngineCommands::copyImageOfMenu),
            ofView("requestAccessibilityTree", EngineCommands::requestAccessibilityTree),
            case(
                """{"command":"setViewport","view":7,"width":1080,"height":2000,"devicePixelRatio":3.0,"framesPerSecond":120.0}""",
            ) { it.setViewport(7, viewport) },
            case("""{"command":"setFrameRate","view":7,"framesPerSecond":90.0}""") { it.setFrameRate(7, 90f) },
            case("""{"command":"setTheme","view":7,"prefersDark":true}""") { it.setTheme(7, true) },
            case("""{"command":"load","view":7,"url":"https://example.com/?a=\"b\""}""") {
                it.load(7, "https://example.com/?a=\"b\"")
            },
            case("""{"command":"reload","view":7,"bypassCache":false}""") { it.reload(7) },
            case("""{"command":"reload","view":7,"bypassCache":true}""") { it.reload(7, bypassCache = true) },
            case("""{"command":"takeSnapshot","view":7,"path":"/cache/7.png"}""") { it.takeSnapshot(7, "/cache/7.png") },
            case("""{"command":"setFullscreen","view":7,"isFullscreen":true}""") { it.setFullscreen(7, true) },
            case("""{"command":"find","view":7,"query":"word","matchesCase":false}""") { it.find(7, "word") },
            case("""{"command":"compose","view":7,"text":"é"}""") { it.compose(7, "é") },
            case("""{"command":"commit","view":7,"text":"a","replacementStart":0,"replacementLength":0}""") { it.commit(7, "a") },
            case("""{"command":"commit","view":7,"text":"a","replacementStart":-2,"replacementLength":2}""") {
                it.commit(7, "a", -2, 2)
            },
            case(
                """{"command":"key","view":7,"isDown":true,"key":"Enter","codePoint":0,"isRepeat":false,"shift":true,
                    "control":false,"alt":false}""",
            ) { it.key(7, isDown = true, key = "Enter", shift = true) },
            case("""{"command":"secondaryClick","view":7,"x":1.5,"y":2.5}""") { it.openContextMenu(7, 1.5f, 2.5f) },
            case("""{"command":"selectText","view":7,"action":2,"x":1.5,"y":2.5}""") {
                it.selectText(7, PageInput.Touch.Move, 1.5f, 2.5f)
            },
            case("""{"command":"menuNavigation","view":7,"menu":4,"target":"link","action":"openInPrivateTab"}""") {
                it.navigateFromMenu(7, 4, EngineCommands.MenuTarget.Link, EngineCommands.MenuAction.OpenInPrivateTab)
            },
            case("""{"command":"menuMedia","view":7,"action":1}""") { it.controlMediaOfMenu(7, MediaMenuAction.ToggleMute) },
            case("""{"command":"performAccessibilityAction","view":7,"node":3,"action":"activate"}""") {
                it.performAccessibilityAction(7, 3, "activate")
            },
            case("""{"command":"setPermission","view":7,"origin":"https://a.example","permission":"camera","decision":2}""") {
                it.setPermission(7, "https://a.example", Permission.Camera, PermissionDecision.Block)
            },
            case("""{"command":"setPermission","view":7,"origin":"https://a.example","permission":"geolocation"}""") {
                it.setPermission(7, "https://a.example", Permission.Location, null)
            },
            case("""{"command":"resetPermissions","view":7,"origin":"https://a.example"}""") {
                it.resetPermissions(7, "https://a.example")
            },
            case("""{"command":"captureAuthorizationChanged","device":"microphone","granted":true}""") {
                it.captureAuthorizationChanged(Permission.Microphone, true)
            },
            // Answers
            answer("") { it.answer(Question.Alert(5, 7, "", "")) },
            answer(""","accepted":true""") { it.answer(Question.Confirm(5, 7, "", ""), accepted = true) },
            answer(""","text":"Me"""") { it.answer(Question.Prompt(5, 7, "", "", ""), "Me") },
            answer(""","text":""""") { it.answer(Question.Prompt(5, 7, "", "", ""), "") },
            answer("") { it.answer(Question.Prompt(5, 7, "", "", ""), null) },
            answer(""","accepted":false""") { it.answer(Question.LeavePage(5, 7), accepted = false) },
            answer(""","accepted":true""") { it.answer(Question.OpenExternalApplication(5, 7, "", "", ""), accepted = true) },
            answer(""","userName":"me","password":"secret"""") { it.answer(Question.SignIn(5, 7, ""), "me", "secret") },
            answer("") { it.answer(Question.SignIn(5, 7, ""), null, "secret") },
            answer(""","accepted":true""") { it.answer(Question.Paste(5, 7), accepted = true) },
            answer(""","outcome":"allowOnce"""") {
                it.answer(Question.AskPermission(5, 7, Permission.Camera, "", false), PermissionOutcome.AllowOnce)
            },
            answer(""","value":"2027-01-01"""") { it.answer(Question.PickDate(5, 7, "date", "", "", ""), "2027-01-01") },
            answer("") { it.answer(Question.PickDate(5, 7, "date", "", "", ""), null) },
            answer(""","item":2""") { it.answer(Question.Select(5, 7, emptyList()), 2) },
            answer("") { it.answer(Question.Select(5, 7, emptyList()), null) },
            answer(""","files":[{"name":"a.txt","descriptor":42,"lastModified":1000},{"name":"b.txt","descriptor":43}]""") {
                it.answer(
                    Question.PickFiles(5, 7, emptyList(), true),
                    listOf(PickedFile("a.txt", 42, 1000), PickedFile("b.txt", 43, null)),
                )
            },
            answer(""","files":[]""") { it.answer(Question.PickFiles(5, 7, emptyList(), true), emptyList()) },
            answer(""","granted":true""") { it.answer(Question.CaptureAuthorization(5, Permission.Camera), granted = true) },
            answer(""","text":"copied"""") { it.answer(Question.ReadClipboard(5), "copied", null) },
            answer("") { it.answer(Question.ReadClipboard(5), null, null) },
            answer(""","path":"/data/file"""") { it.answer(Question.DownloadPath(5, "file"), "/data/file") },
            answer(""","isDenied":true""") { it.answer(Question.Position(5), null, isDenied = true) },
            answer(""","latitude":48.85,"longitude":2.35,"accuracy":10.0,"speed":1.5""") {
                it.answer(Question.Position(5), Position(48.85, 2.35, 10.0, null, null, null, 1.5), isDenied = false)
            },
            answer(""","handler":3,"name":"Maps"""") { it.answer(Question.ExternalHandler(5, ""), 3, "Maps") },
            answer("") { it.answer(Question.ExternalHandler(5, ""), null, null) },
            answer(""","launched":false""") { it.answer(Question.ExternalLaunch(5, 3, ""), launched = false) },
            answer(""","success":true""") { it.answer(Question.ClearHistory(5, 0), success = true) },
            // Downloads, notifications and media
            ofId("cancelDownload", EngineCommands::cancelDownload),
            ofId("pauseDownload", EngineCommands::pauseDownload),
            ofId("resumeDownload", EngineCommands::resumeDownload),
            ofId("retryDownload", EngineCommands::retryDownload),
            ofId("removeDownload", EngineCommands::removeDownload),
            ofId("notificationShown", EngineCommands::notificationShown),
            ofId("notificationFailed", EngineCommands::notificationFailed),
            ofId("notificationClicked", EngineCommands::notificationClicked),
            case("""{"command":"notificationClosed","id":7,"byUser":true}""") { it.notificationClosed(7, byUser = true) },
            case("""{"command":"mediaAction","action":8,"seekTime":12.5}""") {
                it.controlMedia(MediaSessionState.Action.SeekTo, 12.5)
            },
            case("""{"command":"mediaAction","action":1}""") { it.controlMedia(MediaSessionState.Action.Pause) },
            case("""{"command":"position","watch":2,"isDenied":false}""") { it.sendPosition(2, null, isDenied = false) },
            case("""{"command":"updateColorPicker","view":7,"picker":2,"color":255,"isClosed":false}""") {
                it.updateColorPicker(7, 2, 255, isClosed = false)
            },
            // The browser
            case("""{"command":"updateSettings","changes":"{\"firstRunComplete\":true}"}""") {
                it.updateSettings(Json.parseToJsonElement("""{"firstRunComplete":true}""").jsonObject)
            },
            case("""{"command":"updateEnvironment","prefersDark":true}""") {
                it.updateEnvironment(Json.parseToJsonElement("""{"prefersDark":true}""").jsonObject)
            },
            case("""{"command":"setUserAgent","userAgent":"Mozilla/5.0"}""") { it.setUserAgent("Mozilla/5.0") },
            case("""{"command":"fetchSearchSuggestions","request":1,"engine":"Qwant","query":"a","isPrivate":false}""") {
                it.fetchSearchSuggestions(1, "Qwant", "a", isPrivate = false)
            },
            case("""{"command":"endPrivateSession"}""") { it.endPrivateSession() },
            case("""{"command":"clearBrowsingData","keptSites":["example.com"],"cachedFiles":true,"siteData":false,"since":5}""") {
                it.clearBrowsingData(cachedFiles = true, siteData = false, since = 5, keptSites = setOf("example.com"))
            },
            case("""{"command":"restart"}""") { it.restart() },
            // Tabs without a page
            case("""{"command":"putTabToSleep","view":7,"tab":3}""") { it.putTabToSleep(7, tabId = 3) },
            case("""{"command":"forgetTab","tab":3}""") { it.forgetTab(3) },
            // The small window of a video
            case(
                """{"command":"pictureInPictureResized","view":7,"width":1080,"height":2000,"devicePixelRatio":3.0,
                    "framesPerSecond":120.0}""",
            ) { it.resizePictureInPicture(7, viewport) },
            case("""{"command":"pictureInPictureClosed","view":7,"keepsPlaying":true}""") {
                it.closePictureInPicture(7, keepsPlaying = true)
            },
            case("""{"command":"timeZoneChanged"}""") { it.timeZoneChanged() },
        )
    }
}

class PasswordInCommandsTest {
    @Test
    fun `no password is sent once the user changed their mind`() {
        val sent = mutableListOf<String>()
        EngineCommands(sent::add).answer(Question.SignIn(1, 2, "https://example.com/"), userName = null, password = "secret")
        assertFalse(sent.single().contains("secret"))
        assertTrue((Json.parseToJsonElement(sent.single()) as JsonObject).keys == setOf("command", "id"))
    }
}
