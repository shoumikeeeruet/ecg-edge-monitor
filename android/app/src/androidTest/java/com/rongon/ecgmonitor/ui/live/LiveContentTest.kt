package com.rongon.ecgmonitor.ui.live

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.ui.theme.EcgTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the Live screen states. Run with ./gradlew connectedDebugAndroidTest. */
@RunWith(AndroidJUnit4::class)
class LiveContentTest {

    @get:Rule
    val rule = createComposeRule()

    private fun show(state: LiveUiState, onStart: () -> Unit = {}) {
        rule.setContent {
            EcgTheme { LiveContent(state, canStart = true, onStart = onStart, onStop = {}, onChooseDevice = {}) }
        }
    }

    @Test
    fun leadOff_showsBannerAndHidesRhythm() {
        show(sampleState(sampleReading(quality = QualityLabel.BAD, rhythm = RhythmLabel.AF, leadOff = true)))
        rule.onNodeWithTag("banner_lead_off").assertIsDisplayed()
        rule.onNodeWithText("Possible AF pattern").assertDoesNotExist()
    }

    @Test
    fun badQuality_showsNoisyBanner() {
        show(sampleState(sampleReading(quality = QualityLabel.BAD, rhythm = RhythmLabel.AF)))
        rule.onNodeWithTag("banner_bad").assertIsDisplayed()
    }

    @Test
    fun af_showsCarefulWording() {
        show(sampleState(sampleReading(rhythm = RhythmLabel.AF)))
        rule.onNodeWithText("Possible AF pattern detected. This is a screening hint, not a diagnosis.").assertExists()
    }

    @Test
    fun disconnected_startButtonWorks() {
        var started = 0
        show(sampleState(null, connected = false), onStart = { started++ })
        rule.onNodeWithTag("start_button").performClick()
        assertEquals(1, started)
    }
}
