package uk.ac.londonmet.shifthub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RotaModelTest {
    @Test
    fun minutes_parsesValid24HourTimesAndMidnightEnd() {
        assertEquals(1440, minutes("00:00"))
        assertEquals(1440, minutes("24:00"))
        assertEquals(540, minutes("9:00"))
        assertEquals(960, minutes("16:00"))
        assertEquals(1320, minutes("22:00"))
        assertEquals(1439, minutes("23:59"))
    }

    @Test
    fun minutes_rejectsInvalidTimes() {
        assertNull(minutes(""))
        assertNull(minutes("25:00"))
        assertNull(minutes("12:60"))
        assertNull(minutes("invalid"))
    }

    @Test
    fun clock_formatsMinutesAs24HourString() {
        assertEquals("00:00", clock(0))
        assertEquals("00:00", clock(1440))
        assertEquals("09:05", clock(545))
        assertEquals("16:00", clock(960))
        assertEquals("22:00", clock(1320))
    }
}
