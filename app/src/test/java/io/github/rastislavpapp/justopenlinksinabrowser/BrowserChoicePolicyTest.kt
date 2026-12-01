package io.github.rastislavpapp.justopenlinksinabrowser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserChoicePolicyTest {

    @Test
    fun defaultOpeningModeIsAsk() {
        assertEquals(OpeningMode.ASK, OpeningMode.DEFAULT)
        assertEquals(OpeningMode.ASK, OpeningMode.fromPrefValue(null))
        assertEquals(OpeningMode.ASK, OpeningMode.fromPrefValue("unknown"))
        assertEquals(OpeningMode.ALWAYS, OpeningMode.fromPrefValue("always"))
    }

    @Test
    fun askModeWithMultipleBrowsersShowsChooser() {
        val result = BrowserChoicePolicy.decide(
            availablePackages = listOf("org.mozilla.firefox", "com.android.chrome"),
            mode = OpeningMode.ASK,
            fixedPackage = "com.android.chrome",
            hostRulePackage = null,
        )
        assertEquals(
            BrowserResolution.ShowChooser(listOf("org.mozilla.firefox", "com.android.chrome")),
            result,
        )
    }

    @Test
    fun hostRuleOverridesAskModeWhenInstalled() {
        val result = BrowserChoicePolicy.decide(
            availablePackages = listOf("org.mozilla.firefox", "com.android.chrome"),
            mode = OpeningMode.ASK,
            fixedPackage = null,
            hostRulePackage = "org.mozilla.firefox",
        )
        assertEquals(BrowserResolution.OpenDirectly("org.mozilla.firefox"), result)
    }

    @Test
    fun uninstalledHostRuleFallsBackToAskChooser() {
        val result = BrowserChoicePolicy.decide(
            availablePackages = listOf("org.mozilla.firefox", "com.android.chrome"),
            mode = OpeningMode.ASK,
            fixedPackage = null,
            hostRulePackage = "com.brave.browser",
        )
        assertEquals(
            BrowserResolution.ShowChooser(listOf("org.mozilla.firefox", "com.android.chrome")),
            result,
        )
    }

    @Test
    fun singleAvailableBrowserOpensDirectlyEvenInAskMode() {
        val result = BrowserChoicePolicy.decide(
            availablePackages = listOf("org.mozilla.firefox"),
            mode = OpeningMode.ASK,
            fixedPackage = null,
            hostRulePackage = null,
        )
        assertEquals(BrowserResolution.OpenDirectly("org.mozilla.firefox"), result)
    }

    @Test
    fun alwaysModeUsesFixedPackageOrFallsBackToFirst() {
        assertEquals(
            BrowserResolution.OpenDirectly("com.android.chrome"),
            BrowserChoicePolicy.decide(
                availablePackages = listOf("org.mozilla.firefox", "com.android.chrome"),
                mode = OpeningMode.ALWAYS,
                fixedPackage = "com.android.chrome",
                hostRulePackage = null,
            ),
        )
        assertEquals(
            BrowserResolution.OpenDirectly("org.mozilla.firefox"),
            BrowserChoicePolicy.decide(
                availablePackages = listOf("org.mozilla.firefox", "com.android.chrome"),
                mode = OpeningMode.ALWAYS,
                fixedPackage = "com.removed.browser",
                hostRulePackage = null,
            ),
        )
    }

    @Test
    fun noBrowsersReturnsNoBrowsers() {
        assertEquals(
            BrowserResolution.NoBrowsers,
            BrowserChoicePolicy.decide(
                availablePackages = emptyList(),
                mode = OpeningMode.ASK,
                fixedPackage = null,
                hostRulePackage = null,
            ),
        )
    }
}
