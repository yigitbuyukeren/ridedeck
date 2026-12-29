package com.ridedeck.app

import com.ridedeck.app.data.CameraPlan
import com.ridedeck.app.data.shortestTurn
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraPlanTest {
    @Test
    fun movingChaseArrowStaysUprightDuringEntryAndTurns() {
        for (camera in listOf(0.0, 58.0, 71.0, 85.0, 270.0)) {
            val angle = CameraPlan.markerRotation(71.0, camera, 150.0, moving = true, follow = true)
            assertEquals(0.0, angle, 0.0)
        }
    }

    @Test
    fun overviewAndFreeRotationUseActualCameraBearingAcrossNorth() {
        fun rotation(camera: Double) = CameraPlan.markerRotation(10.0, camera, 120.0, moving = true, follow = false)
        assertEquals(20.0, rotation(350.0), 1e-9)
        assertEquals(10.0, rotation(0.0), 1e-9)
        assertEquals(-80.0, rotation(90.0), 1e-9)
    }

    @Test
    fun stoppedArrowUsesCompassOrLastHeadingRelativeToCamera() {
        for (follow in listOf(false, true)) {
            fun rotation(compass: Double?) = CameraPlan.markerRotation(60.0, 20.0, compass, moving = false, follow = follow)
            assertEquals(-30.0, rotation(350.0), 1e-9)
            assertEquals(40.0, rotation(null), 1e-9)
        }
    }

    @Test
    fun cameraTurnsTheShortWayWithBoundedStepsAtMiniAndFullFrameRates() {
        for (direction in listOf(-1, 1)) {
            for (fps in listOf(15, 20, 30, 60, 120)) {
                var heading = if (direction > 0) 350.0 else 10.0
                val target = (heading + direction * 90.0 + 360.0) % 360.0
                repeat(fps) {
                    val next = CameraPlan.easeHeading(heading, target, 1.0 / fps)
                    val delta = direction * shortestTurn(next - heading)
                    assertTrue("step $delta at $fps fps", delta in 0.0..(210.0 / fps + 1e-8))
                    heading = next
                }
                assertTrue("heading $heading at $fps fps", abs(shortestTurn(target - heading)) < 0.5)
            }
        }
    }
}
