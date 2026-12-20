package com.igprod.solaris

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose gave accessibility services the text typed in a password field, where Android's own password fields give
 * dots (seen on the phone, 14 Dec 2026): password fields give one dot per character and are marked sensitive, while
 * autofill still reads the whole password. The other fields are unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PasswordFieldTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun passwordFieldsGiveAccessibilityDotsAndAutofillTheText() {
        compose.setContent {
            SolarisTheme {
                Column {
                    SolarisField(value = "audit-user", onValueChange = {}, label = "Account")
                    SolarisField(value = "not-a-real-password", onValueChange = {}, label = "Password", password = true)
                }
            }
        }
        val password = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)

        compose.onNode(hasSetTextAction() and password)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.IsSensitiveData, true))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("\u2022".repeat(19))))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.InputText, AnnotatedString("not-a-real-password")))
        compose.onNode(hasSetTextAction() and !password)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.IsSensitiveData))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("audit-user")))
    }
}
