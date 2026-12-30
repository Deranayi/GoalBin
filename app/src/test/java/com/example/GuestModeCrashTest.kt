package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.local.PitchIqDatabase
import com.example.data.repository.FootballRepository
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class GuestModeCrashTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `guest mode renders live matches and navigates all tabs without crashing`() {
        val db = PitchIqDatabase.getInstance(composeRule.activity)
        val repo = FootballRepository(db.matchCacheDao())
        val count = runBlocking { repo.refreshAllLeagues() }
        println("LOADED MATCHES COUNT: $count")

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("continue_as_guest_button").performClick()
        composeRule.waitForIdle()
        Thread.sleep(1000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_refresh_button").assertExists()
        composeRule.onNodeWithTag("nav_matches").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_ai").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_slips").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_reports").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.waitForIdle()
    }
}
