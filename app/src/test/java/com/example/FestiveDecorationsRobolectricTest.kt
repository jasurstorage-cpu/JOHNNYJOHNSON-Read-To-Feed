package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.data.remote.firebase.NewYearEventConfig
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CrispCreamPalette
import com.example.ui.theme.FestiveConstellationBackdrop
import com.example.ui.theme.FestivePineSprigCorner
import com.example.ui.theme.FestiveSparkleCluster
import com.example.ui.theme.FestiveTinyStar
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.WarmCharcoalPalette
import com.example.ui.theme.isNewYearDecorEnabled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FestiveDecorationsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun festiveDecorations_renderInBothThemes_independentOfCalendarDate() {
        var enabledInCream = false
        var enabledInCharcoal = false

        composeRule.setContent {
            Column {
                MyApplicationTheme(appTheme = AppTheme.CRISP_CREAM, reducedMotion = true) {
                    enabledInCream = isNewYearDecorEnabled()
                    FestiveTopGarland()
                    FestiveSparkleCluster(
                        tag = "festive_rabbit_sparkle",
                        modifier = Modifier.size(16.dp)
                    )
                    FestiveTinyStar(
                        tag = "festive_tiny_star",
                        modifier = Modifier.size(12.dp)
                    )
                    FestivePineSprigCorner()
                    FestiveConstellationBackdrop(modifier = Modifier.size(120.dp, 40.dp))
                }
                MyApplicationTheme(appTheme = AppTheme.WARM_CHARCOAL, reducedMotion = true) {
                    enabledInCharcoal = isNewYearDecorEnabled()
                }
            }
        }

        composeRule.waitForIdle()
        assertTrue("Crisp Cream festive palette flag must be enabled", enabledInCream)
        assertTrue("Warm Charcoal festive palette flag must be enabled", enabledInCharcoal)
        assertTrue(CrispCreamPalette.isFestiveDecorEnabled)
        assertTrue(WarmCharcoalPalette.isFestiveDecorEnabled)

        composeRule.onNodeWithTag("festive_top_garland", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("festive_rabbit_sparkle", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("festive_tiny_star", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("festive_pine_sprig_corner", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("festive_constellation_backdrop", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun festiveDecorations_hideWhenPaletteDisablesFestiveMode() {
        var enabledWhenDisabled = true
        val nonFestivePalette = CrispCreamPalette.copy(isFestiveDecorEnabled = false)

        composeRule.setContent {
            CompositionLocalProvider(LocalAppColors provides nonFestivePalette) {
                enabledWhenDisabled = isNewYearDecorEnabled()
                FestiveTopGarland()
                FestiveSparkleCluster(
                    tag = "festive_rabbit_sparkle",
                    modifier = Modifier.size(16.dp)
                )
                FestiveTinyStar(
                    tag = "festive_tiny_star",
                    modifier = Modifier.size(12.dp)
                )
                FestivePineSprigCorner()
                FestiveConstellationBackdrop(modifier = Modifier.size(120.dp, 40.dp))
            }
        }

        composeRule.waitForIdle()
        assertFalse("Festive flag must be false when palette disables it", enabledWhenDisabled)
        assertTrue(composeRule.onAllNodesWithTag("festive_top_garland", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("festive_rabbit_sparkle", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("festive_tiny_star", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("festive_pine_sprig_corner", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("festive_constellation_backdrop", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun newYearEventWindow_distinguishesFestiveAndRegularPeriodsDeterministically() {
        val event = NewYearEventConfig(
            enabled = true,
            endDateIso = "2026-12-31",
            targetCookies = 250
        )

        // Festive period (before and on end date)
        assertTrue(event.isWithinEventWindow("2026-12-20"))
        assertTrue(event.isWithinEventWindow("2026-12-31"))

        // Regular period (after end date)
        assertFalse(event.isWithinEventWindow("2027-01-01"))
        assertFalse(event.isWithinEventWindow("2027-01-02"))
        assertFalse(event.isWithinEventWindow("2027-06-15"))

        // Disabled event is never active even during festive dates
        assertFalse(event.copy(enabled = false).isWithinEventWindow("2026-12-25"))
    }
}
