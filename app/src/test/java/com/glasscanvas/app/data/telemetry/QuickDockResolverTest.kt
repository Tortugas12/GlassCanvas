package com.glasscanvas.app.data.telemetry

import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.UtilityAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickDockResolverTest {

    @Test
    fun `normalizeWebUrl preserves schemes, ports, and local mDNS or LAN hosts`() {
        assertEquals("https://example.com", QuickDockResolver.normalizeWebUrl("example.com"))
        assertEquals("http://homeassistant.local:8123", QuickDockResolver.normalizeWebUrl("homeassistant.local:8123"))
        assertEquals("http://192.168.1.50:8080/dash", QuickDockResolver.normalizeWebUrl("192.168.1.50:8080/dash"))
        assertEquals("https://nas.local/app", QuickDockResolver.normalizeWebUrl("https://nas.local/app"))
        assertNull(QuickDockResolver.normalizeWebUrl("   "))
    }

    @Test
    fun `normalizeShortcutUri supports web URLs and Android deep-link or intent URIs`() {
        assertTrue(QuickDockResolver.isDeepLinkUri("intent:#Intent;action=android.intent.action.VIEW;end"))
        assertTrue(QuickDockResolver.isDeepLinkUri("spotify:playlist:123"))
        assertTrue(QuickDockResolver.isDeepLinkUri("tel:+15551234567"))
        assertFalse(QuickDockResolver.isDeepLinkUri("https://example.com"))
        assertFalse(QuickDockResolver.isDeepLinkUri("example.com"))

        assertEquals(
            "spotify:playlist:123",
            QuickDockResolver.normalizeShortcutUri("spotify:playlist:123")
        )
        assertEquals(
            "https://example.com/path",
            QuickDockResolver.normalizeShortcutUri("example.com/path")
        )
        assertEquals(
            "intent:#Intent;action=android.intent.action.VIEW;end",
            QuickDockResolver.normalizeShortcutUri("intent:#Intent;action=android.intent.action.VIEW;end")
        )
    }

    @Test
    fun `extractHostLabel handles web URLs, deep links, and intent URIs`() {
        assertEquals("example.com", QuickDockResolver.extractHostLabel("https://www.example.com/news"))
        assertEquals("Shortcut", QuickDockResolver.extractHostLabel("intent:#Intent;action=android.intent.action.VIEW;end"))
        assertEquals("tel", QuickDockResolver.extractHostLabel("tel:+15551234567"))
    }

    @Test
    fun `dockItem defaults and utility model preserve backward compatibility`() {
        val appItem = DockItem(id = "1", label = "Phone", packageName = "com.android.dialer")
        assertEquals(DockItemType.APP, appItem.itemType)
        assertNull(appItem.utilityAction)

        val shortcutItem = DockItem(
            id = "2",
            label = "Home",
            url = "homeassistant.local:8123",
            itemType = DockItemType.SHORTCUT
        )
        assertEquals(DockItemType.SHORTCUT, shortcutItem.itemType)

        val utilityItem = DockItem(
            id = "3",
            label = "Flashlight",
            itemType = DockItemType.UTILITY,
            utilityAction = UtilityAction.FLASHLIGHT
        )
        assertEquals(DockItemType.UTILITY, utilityItem.itemType)
        assertEquals(UtilityAction.FLASHLIGHT, utilityItem.utilityAction)
    }

    @Test
    fun `a shortcut that cannot be opened is explained by name`() {
        val removedApp = DockItem(id = "a", label = "Maps", packageName = "com.gone", itemType = DockItemType.APP)
        assertEquals(
            "Maps can't be opened. It may have been removed or turned off.",
            QuickDockResolver.launchFailureMessage(removedApp)
        )
        assertEquals(
            "This app can't be opened. It may have been removed or turned off.",
            QuickDockResolver.launchFailureMessage(removedApp.copy(label = ""))
        )
        assertEquals(
            "Router can't be opened.",
            QuickDockResolver.launchFailureMessage(DockItem(id = "u", label = "Router", itemType = DockItemType.SHORTCUT))
        )
        assertEquals(
            null,
            QuickDockResolver.launchFailureMessage(DockItem(id = "t", label = "Wi-Fi", itemType = DockItemType.UTILITY))
        )
    }
}
