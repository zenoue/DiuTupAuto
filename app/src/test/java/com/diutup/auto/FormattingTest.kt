package com.diutup.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattingTest {
    @Test fun views() {
        assertEquals("950 lượt xem", Formatting.views(950, "lượt xem"))
        assertEquals("1,2 N lượt xem", Formatting.views(1_234, "lượt xem"))
        assertEquals("3,5 Tr lượt xem", Formatting.views(3_471_364, "lượt xem"))
        assertEquals("120 Tr lượt xem", Formatting.views(120_400_000, "lượt xem"))
        assertEquals("2 Tỷ lượt xem", Formatting.views(2_000_000_000, "lượt xem"))
        assertNull(Formatting.views(-1, "lượt xem"))
    }

    @Test fun duration() {
        assertEquals("2:53", Formatting.duration(173))
        assertEquals("2:05:19", Formatting.duration(7519))
        assertNull(Formatting.duration(0))
    }

    @Test fun videoId() {
        assertEquals("KIvToUOc2Tc", YouTubeRepo.videoId("https://www.youtube.com/watch?v=KIvToUOc2Tc&t=1"))
        assertEquals("KIvToUOc2Tc", YouTubeRepo.videoId("https://youtu.be/KIvToUOc2Tc"))
        assertNull(YouTubeRepo.videoId("https://www.youtube.com/channel/x"))
    }
}
