package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.SkinButtonRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class SkinButtonRouteTest {
    @Test
    fun shortAndLongPressRouteSeparately() {
        assertEquals(SkinButtonRoute.Destination.CYCLE_PRESET_IN_IME,
            SkinButtonRoute.destination(longPress = false))
        assertEquals(SkinButtonRoute.Destination.OPEN_APP_CUSTOM_SKIN,
            SkinButtonRoute.destination(longPress = true))
    }
}
