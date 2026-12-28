package com.ridedeck.app

import com.ridedeck.app.data.JunctionSign
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Place
import com.ridedeck.app.ui.TurnLabel
import com.ridedeck.app.ui.arrivingAt
import com.ridedeck.app.ui.turnLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadGuidanceTest {
    private fun maneuver(
        type: Int = 10,
        instruction: String = "Turn right.",
        streetNames: List<String> = emptyList(),
        sign: JunctionSign? = null,
        roundaboutExit: Int = 0,
    ) = Maneuver(
        type = type,
        instruction = instruction,
        alert = "",
        verbal = "",
        lengthM = 300.0,
        beginIndex = 0,
        roundaboutExit = roundaboutExit,
        streetNames = streetNames,
        sign = sign,
    )

    @Test fun signUsesPlatesCapsTowardAtThreeAndMarksMotorwayUnlessDRoad() {
        val motorway = turnLabel(
            maneuver(
                type = 20,
                instruction = "Take exit K-17.",
                sign = JunctionSign(
                    plates = listOf("K-17", "O-7"),
                    toward = listOf("Karasu", "Sakarya", "Kocaeli", "İstanbul"),
                ),
            ),
        )
        assertEquals(listOf("K-17", "O-7"), motorway.plates)
        assertEquals("Karasu, Sakarya, Kocaeli", motorway.text)
        assertTrue(motorway.motorway)

        val dRoadSign = turnLabel(
            maneuver(
                type = 20,
                sign = JunctionSign(plates = listOf("D100"), toward = emptyList()),
            ),
        )
        assertEquals(listOf("D100"), dRoadSign.plates)
        assertNull(dRoadSign.text)
        assertFalse(dRoadSign.motorway)
    }

    @Test fun streetNumbersClassifyDOEAndSetMotorwayFlag() {
        val dRoad = turnLabel(maneuver(streetNames = listOf("D400", "Atatürk Bulvarı")))
        assertEquals(TurnLabel(listOf("D400"), "Atatürk Bulvarı", motorway = false), dRoad)

        val oRoad = turnLabel(maneuver(streetNames = listOf("O-4", "Anadolu Otoyolu")))
        assertEquals(TurnLabel(listOf("O-4"), "Anadolu Otoyolu", motorway = true), oRoad)

        val eRoad = turnLabel(maneuver(streetNames = listOf("E 90", "Çevre Yolu")))
        assertEquals(TurnLabel(listOf("E 90"), "Çevre Yolu", motorway = true), eRoad)
    }

    @Test fun normalTurnHandlesNumberOnlyNameOnlyAndNeither() {
        assertEquals(
            TurnLabel(listOf("D100"), null, motorway = false),
            turnLabel(maneuver(streetNames = listOf("D100"))),
        )
        assertEquals(
            TurnLabel(emptyList(), "Bağdat Caddesi", motorway = false),
            turnLabel(maneuver(streetNames = listOf("Bağdat Caddesi"))),
        )
        assertEquals(
            TurnLabel(emptyList(), "Turn right", motorway = false),
            turnLabel(maneuver(instruction = "Turn right.")),
        )
    }

    @Test fun roundaboutKeepsFullSentenceWithoutPlates() {
        val label = turnLabel(
            maneuver(
                type = 26,
                instruction = "Enter the roundabout and take the 2nd exit.",
                streetNames = listOf("D400", "Cumhuriyet Caddesi"),
                roundaboutExit = 2,
            ),
        )
        assertEquals(
            TurnLabel(emptyList(), "Enter the roundabout and take the 2nd exit", motorway = false),
            label,
        )
    }

    @Test fun arrivalShowsPlaceWhenAheadAndSentenceWhenAtDestination() {
        for (type in 4..6) {
            assertEquals(
                TurnLabel(emptyList(), "Kadıköy", motorway = false),
                turnLabel(maneuver(type = type, instruction = "You have arrived."), arrivingAt = "Kadıköy"),
            )
            assertEquals(
                TurnLabel(emptyList(), "You have arrived", motorway = false),
                turnLabel(maneuver(type = type, instruction = "You have arrived."), arrivingAt = null),
            )
            assertEquals(
                TurnLabel(emptyList(), "You have arrived", motorway = false),
                turnLabel(maneuver(type = type, instruction = "You have arrived."), arrivingAt = "   "),
            )
        }
    }

    @Test fun mergingKeepsTheSentenceBecauseTheArrowHasNoSide() {
        listOf(37 to "Merge right onto O-4", 38 to "Merge left onto O-4").forEach { (type, sentence) ->
            assertEquals(
                TurnLabel(emptyList(), sentence, motorway = false),
                turnLabel(maneuver(type = type, instruction = "$sentence.", streetNames = listOf("O-4"))),
            )
        }
    }

    @Test fun arrivalNamesTheNextStopAndOnAFuelDetourTheStation() {
        fun place(name: String) = Place(name, "", GeoPoint(39.9, 32.8))
        val trip = NavUi(destination = place("İstanbul"), stops = listOf(place("Bolu")), distToNextM = 900)
        assertEquals("Bolu", trip.arrivingAt())
        assertEquals("İstanbul", trip.copy(stopsPassed = 1).arrivingAt())
        assertEquals("Opet", trip.copy(destination = place("Opet"), finalDestination = place("İstanbul")).arrivingAt())
        assertNull(trip.copy(distToNextM = 80).arrivingAt())
    }
}
