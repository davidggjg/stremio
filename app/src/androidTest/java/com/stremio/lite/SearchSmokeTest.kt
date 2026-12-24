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
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives the real app on a device against the real default addons. A crash anywhere in the search
 * path fails the test with the exception that caused it.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SearchSmokeTest {

    @get:Rule(order = 0)
    val notifications: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val field get() = compose.onNode(hasSetTextAction())
    private val results = hasText("Cinemeta · ", substring = true)

    @Before
    fun openSearch() {
        compose.waitUntilAtLeastOneExists(hasText("Cinemeta", substring = true), LOAD_TIMEOUT_MS)
        compose.onNodeWithText("חיפוש").performClick()
    }

    @Test
    fun typingShowsResults() {
        field.performTextInput("batman")
        compose.waitUntilAtLeastOneExists(results, LOAD_TIMEOUT_MS)
        settle()
    }

    /** Typing starts a search by itself; the keyboard's search key then starts the same one again. */
    @Test
    fun pressingSearchAfterTyping() {
        field.performTextInput("batman")
        Thread.sleep(PAST_DEBOUNCE_MS)
        field.performImeAction()
        compose.waitUntilAtLeastOneExists(results, LOAD_TIMEOUT_MS)
        settle()
    }

    /** Keyboards append a space after a suggested word, which searches the same text twice. */
    @Test
    fun trailingSpaceFromTheKeyboard() {
        field.performTextInput("batman")
        Thread.sleep(PAST_DEBOUNCE_MS)
        field.performTextReplacement("batman ")
        compose.waitUntilAtLeastOneExists(results, LOAD_TIMEOUT_MS)
        settle()
    }

    /** Late answers from every search started above have to land before the screen counts as stable. */
    private fun settle() {
        repeat(SETTLE_SECONDS) {
            Thread.sleep(1_000)
            compose.waitForIdle()
        }
        field.assertExists()
    }

    private companion object {
        const val LOAD_TIMEOUT_MS = 60_000L
        const val PAST_DEBOUNCE_MS = 400L
        const val SETTLE_SECONDS = 10
    }
}
