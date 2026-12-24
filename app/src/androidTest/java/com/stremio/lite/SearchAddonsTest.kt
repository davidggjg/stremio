package com.stremio.lite

import android.Manifest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Search against addons that behave less neatly than the defaults, served from the device itself. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SearchAddonsTest {

    @get:Rule(order = 0)
    val notifications: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val server = MockWebServer()
    private val field get() = compose.onNode(hasSetTextAction())

    @After
    fun tearDown() = server.shutdown()

    /** The same text is searched again while the first answers are still on their way. */
    @Test
    fun searchingAgainBeforeASlowAddonAnswers() {
        install("""{"type":"movie","id":"find","extra":[{"name":"search"}]}""", delayMs = 1_500)
        field.performTextInput("batman")
        Thread.sleep(600)
        field.performImeAction()
        assertResultsStayUp()
    }

    @Test
    fun anAddonThatListsACatalogTwice() {
        val catalog = """{"type":"movie","id":"find","extra":[{"name":"search"}]}"""
        install("$catalog,$catalog", delayMs = 0)
        field.performTextInput("batman")
        assertResultsStayUp()
    }

    private fun install(catalogs: String, delayMs: Long) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path == "/manifest.json") {
                    MockResponse().setBody(
                        """{"id":"test.addon","name":"TestAddon","version":"1.0.0","types":["movie"],
                           "resources":["catalog"],"catalogs":[$catalogs]}"""
                    )
                } else {
                    MockResponse()
                        .setHeadersDelay(delayMs, TimeUnit.MILLISECONDS)
                        .setBody("""{"metas":[{"id":"tt1","type":"movie","name":"Found it"}]}""")
                }
        }
        server.start()
        // The defaults finish loading first, so they cannot replace the list this adds to.
        compose.waitUntilAtLeastOneExists(hasText("Cinemeta", substring = true), 60_000)
        runBlocking {
            AppContainer.get(compose.activity).addons
                .installFromUrl(server.url("/manifest.json").toString())
                .getOrThrow()
        }
        compose.onNodeWithText("חיפוש").performClick()
    }

    private fun assertResultsStayUp() {
        compose.waitUntilAtLeastOneExists(hasText("TestAddon · ", substring = true), 30_000)
        repeat(6) {
            Thread.sleep(1_000)
            compose.waitForIdle()
        }
        field.assertExists()
    }
}
