package com.igprod.solaris.feature.protection

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.model.AutoBlock
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Auto Block rule's number boxes take digits only, and Save sends what they show. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoBlockRuleDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun numberBoxesTakeDigitsOnly() {
        var saved: AutoBlock? = null
        val rule = AutoBlock(enabled = true, attempts = 10, withinMinutes = 5, expires = false, expireDays = 0)
        compose.setContent {
            SolarisTheme { AutoBlockRuleDialog(rule, busy = false, onSave = { saved = it }, onDismiss = {}) }
        }
        val attempts = compose.onNodeWithContentDescription("Failed sign-ins")

        // A dot from the number keyboard used to stay in the box while the rule kept the number without it.
        attempts.performTextInput(".")
        attempts.assertTextEquals("10")
        attempts.performTextInput("5")
        attempts.assertTextEquals("105")
        // Six digits: one more than the box takes.
        attempts.performTextReplacement("123456")
        attempts.assertTextEquals("105")

        compose.onNodeWithText("Save").performClick()
        assertEquals(105, saved?.attempts)
    }
}
