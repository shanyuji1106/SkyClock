package com.justin.skyclock

import com.justin.skyclock.content.*
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class ClockTest {
    @Test fun savesByNameAcrossFaceRemoval() {
        assertEquals(listOf("云朵", "雾镜", "冰川", "暮金"), Face.entries.map { it.title })
        for (face in Face.entries) assertSame(face, Face.restore(face.name))
        assertSame(Face.CLOUD, Face.restore("STARS"))
        assertSame(Face.CLOUD, Face.restore(null))
    }

    @Test fun midnightAndNoon() {
        assertEquals("00:00", localDisplay(LocalTime.MIDNIGHT))
        assertEquals("12:00", localDisplay(LocalTime.NOON))
        assertEquals("23:59", localDisplay(LocalTime.MAX))
    }
    @Test fun runningAndPause() {
        val timer = Timer().advance(0)
        assertEquals("25:00", timer.display(1))
        assertEquals("24:59", timer.display(1000))
        val paused = timer.advance(12500)
        assertEquals("24:48", paused.display(12345678))
        assertEquals("24:47", paused.advance(13000).display(13500))
    }
    @Test fun workRestCycle() {
        val timer = Timer().advance(50)
        assertEquals("00:01", timer.display(1500049))
        val done = timer.at(1500050)
        assertEquals(Status.DONE, done.status)
        assertEquals("00:00", done.display(9000000))
        val rest = done.advance(9000000)
        assertEquals("05:00", rest.display(9000000))
        assertEquals(Phase.REST, rest.phase)
        assertEquals(Phase.WORK, rest.at(9300000).advance(9300001).phase)
    }
    @Test fun restoredAndOverdue() {
        val timer = Timer(Phase.WORK, Status.RUNNING, 2_000_000)
        assertEquals("25:00", timer.display(0))
        assertEquals("00:13", timer.display(1_987_001))
        assertEquals(Status.DONE, timer.advance(3_000_000).status)
    }

    @Test fun sameBootUsesActualElapsedTimeDespiteWallClockCorrections() {
        val wall = 1_800_000_000_000L
        val saved = Timer().advance(10_000).save(wall, 10_000, 7)
        for (correction in listOf(-3_600_000L, 0L, 3_600_000L)) {
            val restored = saved.restore(wall + 300_000 + correction, 310_000, 7)
            assertEquals("20:00", restored.display(310_000))
            assertEquals(Status.DONE, restored.at(1_510_000).status)
        }
    }

    @Test fun rebootAndLegacyStorageUseBoundedWallDeadline() {
        val wall = 1_800_000_000_000L
        val saved = Timer(Phase.REST).advance(99_000).save(wall, 99_000, 2)
        val legacy = SavedTimer("REST", "RUNNING", wall + 300_000)
        for (snapshot in listOf(saved, legacy)) {
            assertEquals("04:00", snapshot.restore(wall + 60_000, 5000, 3).display(5000))
            assertEquals("05:00", snapshot.restore(wall - 600_000, 5000, 3).display(5000))
            assertEquals(Status.DONE, snapshot.restore(wall + 300_000, 5000, 3).status)
        }
        assertEquals("04:00", saved.restore(wall + 60_000, 5000, -1).display(5000))
    }

    @Test fun pauseAndUnknownSavedStatesSurviveRestart() {
        val paused = Timer().advance(100).advance(15_100)
        val saved = paused.save(100_000, 15_100, 2)
        assertEquals(paused, saved.restore(9_000_000, 0, 3))
        assertEquals("24:45", saved.restore(9_000_000, 0, 3).advance(234).display(234))
        assertEquals(Timer(), saved.copy(phase = "UNKNOWN").restore(0, 0, 3))
        assertEquals(Timer(), saved.copy(status = null).restore(0, 0, 3))
    }
}
