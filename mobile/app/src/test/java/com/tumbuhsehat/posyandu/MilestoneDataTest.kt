package com.tumbuhsehat.posyandu

import com.tumbuhsehat.posyandu.domain.MilestoneData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneDataTest {

    @Test
    fun containsExpectedMilestoneBracketsAndRedFlags() {
        assertEquals(5, MilestoneData.MILESTONES.size)
        assertEquals(4, MilestoneData.RED_FLAGS_SPEECH.size)
        assertEquals(4, MilestoneData.RED_FLAGS_MOTORIK.size)
    }

    @Test
    fun selectsTwelveMonthBracketUpToFourteenMonths() {
        assertEquals("12m", MilestoneData.getMilestoneForAge(0).id)
        assertEquals("12m", MilestoneData.getMilestoneForAge(6).id)
        assertEquals("12m", MilestoneData.getMilestoneForAge(12).id)
        assertEquals("12m", MilestoneData.getMilestoneForAge(14).id)
    }

    @Test
    fun selectsEighteenMonthBracketFromFifteenToTwentyMonths() {
        assertEquals("18m", MilestoneData.getMilestoneForAge(15).id)
        assertEquals("18m", MilestoneData.getMilestoneForAge(18).id)
        assertEquals("18m", MilestoneData.getMilestoneForAge(20).id)
    }

    @Test
    fun selectsTwentyFourMonthBracketFromTwentyOneToTwentyNineMonths() {
        assertEquals("24m", MilestoneData.getMilestoneForAge(21).id)
        assertEquals("24m", MilestoneData.getMilestoneForAge(24).id)
        assertEquals("24m", MilestoneData.getMilestoneForAge(29).id)
    }

    @Test
    fun selectsThirtySixMonthBracketFromThirtyToFortyOneMonths() {
        assertEquals("36m", MilestoneData.getMilestoneForAge(30).id)
        assertEquals("36m", MilestoneData.getMilestoneForAge(36).id)
        assertEquals("36m", MilestoneData.getMilestoneForAge(41).id)
    }

    @Test
    fun selectsPreschoolBracketFromFortyTwoMonthsOnward() {
        assertEquals("48_60m", MilestoneData.getMilestoneForAge(42).id)
        assertEquals("48_60m", MilestoneData.getMilestoneForAge(48).id)
        assertEquals("48_60m", MilestoneData.getMilestoneForAge(60).id)
        assertTrue(MilestoneData.getMilestoneForAge(-3).id == "12m")
    }
}
