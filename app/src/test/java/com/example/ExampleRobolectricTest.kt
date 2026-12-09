package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FilterSettings
import com.example.data.InlineFilterAction
import com.example.data.NavMaskStyle
import com.example.data.SocialPlatform
import com.example.service.ReelBlockerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ReelGuard", appName)
    }

    @Test
    fun `reel blocker scopes strictly to instagram and facebook packages`() {
        assertEquals(
            SocialPlatform.INSTAGRAM,
            ReelBlockerService.platformForPackage("com.instagram.android"),
        )
        assertEquals(
            SocialPlatform.FACEBOOK,
            ReelBlockerService.platformForPackage("com.facebook.katana"),
        )
        assertEquals(
            SocialPlatform.FACEBOOK,
            ReelBlockerService.platformForPackage("com.facebook.lite"),
        )
        assertNull(ReelBlockerService.platformForPackage("com.android.chrome"))
    }

    @Test
    fun `default settings use blank dead zone auto scroll and hide all home reels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshStore = FilterSettings(context)
        val defaults = freshStore.state.value
        assertEquals(NavMaskStyle.BLANK_DEAD_ZONE, defaults.navMaskStyle)
        assertEquals(InlineFilterAction.AUTO_SCROLL_PAST, defaults.inlineFilterAction)
        assertEquals(true, defaults.igHideAllHomeReels)
        assertEquals(350, defaults.actionCooldownMs)
    }

    @Test
    fun `filter settings persist flags enums keywords and cooldown`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = FilterSettings(context)
        store.update {
            it.copy(
                actionCooldownMs = 950,
                igHideAllHomeReels = false,
                navMaskStyle = NavMaskStyle.REPURPOSE_PILL,
                inlineFilterAction = InlineFilterAction.OVERLAY_SHIELD,
                customKeywords = "Suggested for you,Custom tag",
            )
        }
        store.incrementBlockedCount(4)

        val reloaded = FilterSettings(context)
        assertEquals(950, reloaded.state.value.actionCooldownMs)
        assertEquals(false, reloaded.state.value.igHideAllHomeReels)
        assertEquals(NavMaskStyle.REPURPOSE_PILL, reloaded.state.value.navMaskStyle)
        assertEquals(InlineFilterAction.OVERLAY_SHIELD, reloaded.state.value.inlineFilterAction)
        assertEquals(listOf("Suggested for you", "Custom tag"), reloaded.state.value.parsedKeywords())
        assertEquals(4, reloaded.state.value.blockedCount)
    }
}
