package com.deadrater.vitaflow.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LabScreenTest {
    @Test fun allRoutesRoundTrip() {
        LabScreen.entries.forEach { assertEquals(it, LabScreen.fromRoute(it.name)) }
    }

    @Test fun invalidRouteReturnsHome() {
        assertEquals(LabScreen.HOME, LabScreen.fromRoute("unknown"))
    }

    @Test fun moduleListExcludesHome() {
        assertFalse(LabScreen.modules.contains(LabScreen.HOME))
        assertEquals(8, LabScreen.modules.size)
    }
}
