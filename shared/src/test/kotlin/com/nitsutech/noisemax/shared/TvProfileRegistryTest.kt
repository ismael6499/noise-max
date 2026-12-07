package com.nitsutech.noisemax.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvProfileRegistryTest {
    @Test
    fun remembersLastActiveAndIsolatesPinsAcrossMultipleTvs() {
        val (list1, tv1) = TvProfileRegistry.upsertManual(emptyList(), "192.0.2.10", 8765, "Living TV", 100L)
        val (list2, tv2) = TvProfileRegistry.upsertManual(list1, "192.0.2.20", 8765, "Bedroom TV", 200L)

        val withPins = TvProfileRegistry.updateFromTv(
            TvProfileRegistry.updateFromTv(list2, tv1.id, pin = "1111"),
            tv2.id,
            pin = "2222",
        )

        assertEquals(2, withPins.size)
        assertEquals("1111", withPins.first { it.id == tv1.id }.pin)
        assertEquals("2222", withPins.first { it.id == tv2.id }.pin)

        // Explicit lastActiveId takes priority, otherwise falls back to most recent (tv2)
        assertEquals(tv1.id, TvProfileRegistry.resolveInitialActive(withPins, tv1.id)?.id)
        assertEquals(tv2.id, TvProfileRegistry.resolveInitialActive(withPins, null)?.id)
    }

    @Test
    fun dhcpIpChangeUpdatesExistingMdnsProfileWithoutLosingPin() {
        val (list1, tv1) = TvProfileRegistry.upsertDiscovered(
            emptyList(),
            "NoiseMax-LivingRoom",
            "192.0.2.10",
            8765,
            100L,
        )
        val withPin = TvProfileRegistry.updateFromTv(list1, tv1.id, pin = "4321")

        val (list2, updated) = TvProfileRegistry.upsertDiscovered(
            withPin,
            "NoiseMax-LivingRoom",
            "192.0.2.99",
            8765,
            300L,
        )

        assertEquals(1, list2.size)
        assertEquals(tv1.id, updated.id)
        assertEquals("192.0.2.99", updated.host)
        assertEquals("4321", updated.pin)
    }

    @Test
    fun removingActiveFallsBackToNextMostRecent() {
        val (list1, tv1) = TvProfileRegistry.upsertManual(emptyList(), "192.0.2.10", 8765, "TV 1", 100L)
        val (list2, tv2) = TvProfileRegistry.upsertManual(list1, "192.0.2.20", 8765, "TV 2", 200L)

        val (remaining, nextActive) = TvProfileRegistry.remove(list2, tv2.id, currentActiveId = tv2.id)
        assertEquals(1, remaining.size)
        assertEquals(tv1.id, nextActive)

        val (empty, none) = TvProfileRegistry.remove(remaining, tv1.id, currentActiveId = tv1.id)
        assertEquals(0, empty.size)
        assertNull(none)
    }
}
