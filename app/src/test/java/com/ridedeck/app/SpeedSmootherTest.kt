package com.ridedeck.app

import com.ridedeck.app.data.SpeedSmoother
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedSmootherTest {
    private val frameRates = listOf(60, 15)

    @Test fun oneHertzRisesShowEachDigitAtAnEvenPaceBeforeTheNextFix() {
        for (fps in frameRates) {
            val speed = SpeedSmoother()
            speed.update(39.0, 0.0)
            for (target in listOf(44, 49, 54)) {
                val changes = mutableListOf<Int>()
                var previous = speed.digit()
                for (frame in 1..fps) {
                    val before = speed.value
                    val value = speed.update(target.toDouble(), 1.0 / fps, 1000)!!
                    assertTrue(value in before..target.toDouble())
                    val digit = speed.digit()
                    if (digit != previous) {
                        assertEquals("fps=$fps frame=$frame", previous + 1, digit)
                        changes += frame
                        previous = digit
                    }
                }
                assertEquals(5, changes.size)
                assertTrue(changes.first() <= 0.15 * fps)
                assertTrue(changes.last().toDouble() / fps in 0.55..0.8)
                val gaps = changes.zipWithNext { a, b -> b - a }
                assertTrue("fps=$fps changes=$changes", gaps.max() - gaps.min() <= 1)
                assertEquals(target.toDouble(), speed.value, 0.0)
            }
        }
    }

    @Test fun twoKmhRiseSpendsTimeOnTheMiddleDigit() {
        for (fps in frameRates) {
            val speed = SpeedSmoother()
            speed.update(39.0, 0.0)
            val digits = List(fps) {
                speed.update(41.0, 1.0 / fps, 1000)
                speed.digit()
            }
            assertEquals(listOf(39, 40, 41), digits.distinct())
            assertTrue(digits.count { it == 40 } >= 0.1 * fps)
            assertEquals(41, digits.last())
        }
    }

    @Test fun measuredCadenceShortensTheSweepAndLongGapsCannotStretchIt() {
        for (fps in frameRates) {
            fun after(intervalMs: Int, frames: Int): Double {
                val speed = SpeedSmoother()
                speed.update(40.0, 0.0)
                repeat(frames) { speed.update(45.0, 1.0 / fps, intervalMs) }
                return speed.value
            }
            assertEquals(45.0, after(250, fps / 5), 0.0)
            assertTrue(after(1000, fps / 5) in 41.0..42.0)
            assertEquals(45.0, after(2500, fps * 4 / 5), 0.0)
        }
    }

    @Test fun steadyFixesHoldTheMeasurementAndHalfDigitNoiseDoesNotFlicker() {
        for (fps in frameRates) {
            val speed = SpeedSmoother()
            speed.update(39.0, 0.0)
            for (target in listOf(44.0, 44.0, 44.55, 44.45)) {
                repeat(fps) {
                    speed.update(target, 1.0 / fps, 1000)
                    if (speed.value >= 44.0) assertEquals(44, speed.digit())
                }
                assertEquals(target, speed.value, 0.0)
            }
        }
    }

    @Test fun aBrakeInterruptsAnUnfinishedRiseAndMajorChangesSnap() {
        for (fps in frameRates) {
            val speed = SpeedSmoother()
            val dt = 1.0 / fps
            speed.update(50.0, dt)
            repeat(fps / 5) { speed.update(55.0, dt) }
            assertTrue(speed.value < 53.0)
            assertEquals(53.0, speed.update(53.0, dt)!!, 0.0)
            assertEquals(48.0, speed.update(48.0, dt)!!, 0.0)
            assertEquals(0.0, speed.update(0.0, dt)!!, 0.0)
            assertEquals(72.0, speed.update(72.0, dt)!!, 0.0)
        }
    }

    @Test fun signalLossCancelsTheSweepAndRecoveryResetsDigitHysteresis() {
        for (fps in frameRates) {
            val speed = SpeedSmoother()
            val dt = 1.0 / fps
            assertNull(speed.update(null, dt))
            assertEquals(39.0, speed.update(39.0, dt)!!, 0.0)
            speed.update(44.0, dt)
            assertEquals(39, speed.digit())
            assertNull(speed.update(null, dt))
            assertEquals(39.55, speed.update(39.55, dt)!!, 0.0)
            assertEquals(40, speed.digit())
            repeat(fps) { assertEquals(39.55, speed.update(39.55, dt)!!, 0.0) }
        }
    }

    @Test fun aPausedScreenDoesNotReplayAnExpiredFixOnResume() {
        val speed = SpeedSmoother()
        speed.update(39.0, 0.0)
        assertEquals(44.0, speed.update(44.0, 0.0, 5000)!!, 0.0)
        assertEquals(44, speed.digit())
    }
}
