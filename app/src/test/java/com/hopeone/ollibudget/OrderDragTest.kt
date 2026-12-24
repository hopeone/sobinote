package com.hopeone.ollibudget

import org.junit.Assert.assertEquals
import org.junit.Test

class OrderDragTest {
    private val heights = listOf(48, 72, 54, 90)

    @Test fun oneStepInBothDirectionsKeepsTheGrabPoint() {
        val start = OrderDrag(1)
        assertEquals(OrderDrag(0, 18f), start.advance(-30f, heights::getOrNull))
        assertEquals(OrderDrag(2, -24f), start.advance(30f, heights::getOrNull))
        assertEquals(OrderDrag(1, 27f), start.advance(27f, heights::getOrNull))
    }

    @Test fun fastDragToEndsAndReversalUseActualNeighbourHeights() {
        val rows = heights.toMutableList()
        var drag = OrderDrag(0)
        fun move(distance: Float) {
            val next = drag.advance(distance, rows::getOrNull)
            rows.add(next.index, rows.removeAt(drag.index))
            drag = next
        }
        move(216f)
        assertEquals(OrderDrag(3), drag)
        assertEquals(listOf(72, 54, 90, 48), rows)
        move(-46f)
        assertEquals(OrderDrag(2, 44f), drag)
        move(0f)
        assertEquals(OrderDrag(2, 44f), drag)
        move(-170f)
        assertEquals(OrderDrag(0), drag)
        assertEquals(heights, rows)
    }

    @Test fun scrollingAtAnEdgeDoesNotInventAnotherRow() {
        assertEquals(OrderDrag(0, -80f), OrderDrag(0).advance(-80f, heights::getOrNull))
        assertEquals(OrderDrag(3, 60f), OrderDrag(3).advance(60f, heights::getOrNull))
        assertEquals(OrderDrag(2, -26f), OrderDrag(1, 20f).advance(8f, heights::getOrNull))
    }
}
