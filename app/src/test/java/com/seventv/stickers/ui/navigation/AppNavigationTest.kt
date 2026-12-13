package com.seventv.stickers.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigationTest {

    @Test
    fun screenRoutesAndTitlesMatchDesignSpecification() {
        assertEquals("explore", Screen.Explore.route)
        assertEquals("Explore", Screen.Explore.title)

        assertEquals("channel", Screen.Channel.route)
        assertEquals("Channels", Screen.Channel.title)

        assertEquals("studio", Screen.Studio.route)
        assertEquals("Studio", Screen.Studio.title)

        assertEquals("packs", Screen.Packs.route)
        assertEquals("My Packs", Screen.Packs.title)

        assertEquals("pack_detail/{packId}", Screen.PackDetail.route)
        assertEquals("Pack Detail", Screen.PackDetail.title)
        assertEquals("pack_detail/custom_123", Screen.PackDetail.createRoute("custom_123"))
    }

    @Test
    fun bottomNavItemsContainExpectedScreens() {
        assertEquals(4, bottomNavItems.size)
        assertTrue(bottomNavItems.contains(Screen.Explore))
        assertTrue(bottomNavItems.contains(Screen.Channel))
        assertTrue(bottomNavItems.contains(Screen.Studio))
        assertTrue(bottomNavItems.contains(Screen.Packs))
    }

    @Test
    fun bottomNavItemsHaveUniqueRoutesAndTitles() {
        val routes = bottomNavItems.map { it.route }
        val titles = bottomNavItems.map { it.title }
        assertEquals(routes.distinct().size, bottomNavItems.size)
        assertEquals(titles.distinct().size, bottomNavItems.size)
    }

    @Test
    fun packDetailRouteMatchesParam() {
        val route = Screen.PackDetail.createRoute("custom_pack_42")
        assertEquals("pack_detail/custom_pack_42", route)
    }
}
