package com.pwfauth.demo

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.pwfauth.demo.ui.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ScreenTest {
    @get:Rule val ui = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun isPassword() = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password)

    private fun login() {
        val auth = AuthController(context)
        ui.setContent { PwfTheme { SignInScreen(auth) } }
    }

    private fun overview(account: Boolean = true) {
        val fixture = SessionInfo(if (account) "example" else null, "Pixel Forge",
            if (account) "Customer account" else "Studio", null, null, "48271935",
            System.currentTimeMillis(), "")
        val auth = AuthController(context)
        ui.setContent { PwfTheme { HomeScreen(auth, fixture) } }
    }

    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screens") != "true") return
        val image = ui.onRoot().captureToImage().asAndroidBitmap()
        File(context.cacheDir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun click(label: String) {
        ui.onNode(hasText(label) and hasClickAction()).performScrollTo().performClick()
    }

    @Test fun loginFieldsAndRegistration() {
        login()
        ui.onNodeWithTag("License key").assert(isPassword())
        screenshot("login")
        click("Account")
        ui.onNodeWithTag("Password").assert(isPassword())
        click("Create account")
        ui.onNodeWithTag("Email").assertExists()
        click("Back to sign in")
        ui.onNodeWithTag("Email").assertDoesNotExist()
    }

    @Test fun appSecretIsValidatedBeforeNetwork() {
        if (BuildConfig.PWF_APP_SECRET.isNotBlank()) return
        login()
        ui.onNodeWithTag("App secret").assert(isPassword()).performTextInput("invalid")
        ui.onNodeWithTag("License key").performTextInput("example")
        click("Sign in")
        ui.onNodeWithText("64 hexadecimal", substring = true).assertExists()
    }

    @Test fun trialRequiresExplicitConfirmation() {
        login()
        click("Start a free trial")
        ui.onNodeWithText("Start a free trial?").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Start a free trial?").assertDoesNotExist()
    }

    @Test fun licenseOverviewAndAddons() {
        overview(false)
        ui.onNodeWithText("48271935").assertIsDisplayed()
        ui.onNodeWithContentDescription("Copy Support ID").assertHasClickAction()
        ui.onNodeWithText("Change password").assertDoesNotExist()
        screenshot("overview")
        click("Add-ons")
        ui.onNodeWithTag("Add-on key").assert(isPassword()).performTextInput("fixture")
        click("Redeem add-on")
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Redeem this key?").assertDoesNotExist()
    }

    @Test fun downloadNeedsAName() {
        overview()
        click("Protected files")
        ui.onNodeWithText("Download").assertIsNotEnabled()
        ui.onNodeWithTag("File name").performTextInput("guide.pdf")
        ui.onNodeWithText("Download").assertIsEnabled()
    }

    @Test fun changePasswordRequiresConfirmation() {
        overview()
        click("Change password")
        ui.onNodeWithTag("Current password").assert(isPassword()).performTextInput("old")
        ui.onNodeWithTag("New password").assert(isPassword()).performTextInput("new")
        click("Update password")
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Change password?").assertDoesNotExist()
    }

    @Test fun outdatedAppExplainsWhyAccessEnded() {
        val ended = Ended("CLIENT_TOO_OLD", reason("CLIENT_TOO_OLD"))
        ui.setContent { PwfTheme { EndedDialog(ended) {} } }
        ui.onNodeWithText("Update required").assertIsDisplayed()
        ui.onNodeWithText("latest version", substring = true).assertIsDisplayed()
    }
}
