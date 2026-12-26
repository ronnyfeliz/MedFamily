package com.feliz.medfamilia.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ChatBannerVisibilityTrackerTest {

    @Before
    fun setUp() {
        ChatBannerVisibilityTracker.resetForNewSession()
    }

    @Test
    fun bannersDismissIndependentlyPerFamilyAndStayHiddenForSameDay() {
        val day1 = "2026-12-22"
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.STATUS, todayIso = day1))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.SCHEDULE, todayIso = day1))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_b", ChatBannerType.STATUS, todayIso = day1))

        ChatBannerVisibilityTracker.dismiss("fam_a", ChatBannerType.STATUS, todayIso = day1)

        assertFalse(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.STATUS, todayIso = day1))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.SCHEDULE, todayIso = day1))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_b", ChatBannerType.STATUS, todayIso = day1))
    }

    @Test
    fun bannersReappearOnNextCalendarDayOrNewAppProcessSession() {
        val day1 = "2026-12-22"
        val day2 = "2026-12-23"
        ChatBannerVisibilityTracker.dismiss("fam_a", ChatBannerType.STATUS, todayIso = day1)
        ChatBannerVisibilityTracker.dismiss("fam_a", ChatBannerType.SCHEDULE, todayIso = day1)

        assertFalse(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.STATUS, todayIso = day1))
        assertFalse(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.SCHEDULE, todayIso = day1))

        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.STATUS, todayIso = day2))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.SCHEDULE, todayIso = day2))

        ChatBannerVisibilityTracker.resetForNewSession()
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.STATUS, todayIso = day1))
        assertTrue(ChatBannerVisibilityTracker.isVisible("fam_a", ChatBannerType.SCHEDULE, todayIso = day1))
    }
}
