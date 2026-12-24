package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class CookingTimerTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    @Test fun deadlineSurvivesReopeningAndPauseResumeDoesNotResetDuration() {
        val key = CookingTimer.key("test_uid", "recipe", 1)
        val timer = CookingTimer(context, key, "Bước thử nghiệm")
        val started = timer.toggle(CookingClock(90, 90), now = 100_000)
        assertEquals(190_000, started.deadline)
        val restored = CookingTimer(context, key, "Bước thử nghiệm").read(0)
        assertEquals(60, restored.remaining(130_000))
        val paused = timer.toggle(restored, now = 130_000)
        assertEquals(0, paused.deadline)
        assertEquals(60, paused.remaining(999_000))
        val resumed = timer.toggle(paused, now = 200_000)
        assertEquals(260_000, resumed.deadline)
        timer.cancel()
    }
    @Test fun addTimeAndFinishArePersistentAndIndependentAcrossUsers() {
        val first = CookingTimer(context, CookingTimer.key("alice", "recipe", 2), "Bước 2")
        val second = CookingTimer(context, CookingTimer.key("bob", "recipe", 2), "Bước 2")
        val running = first.toggle(CookingClock(60, 60), now = 1_000)
        assertEquals(80, first.add(running, 30, now = 11_000).remaining(11_000))
        assertEquals(60, second.read(60).paused)
        first.finish()
        assertTrue(first.read(60).finished)
        assertEquals(0, first.read(60).remaining(12_000))
        assertEquals(1, CookingClock(1, 1, deadline = 1501).remaining(1500))
        assertEquals(0, CookingClock(1, 1, deadline = 1501).remaining(1502))
    }
    @Test fun resetRestoresOriginalDurationAfterAnyAdjustment() {
        val timer = CookingTimer(context, CookingTimer.key("carol", "recipe", 1), "Bước 1")
        val shorter = timer.add(CookingClock(300, 300), -60, now = 0)
        assertEquals(CookingClock(240, 240), shorter)
        val running = timer.add(timer.toggle(shorter, now = 0), 120, now = 10_000)
        assertEquals(350, running.remaining(10_000))
        assertEquals(320, timer.add(running, -30, now = 10_000).remaining(10_000))
        assertEquals(CookingClock(300, 300), timer.reset(300))
        assertEquals(CookingClock(300, 300), timer.read(300))
    }
}
