package com.example

import com.example.data.remote.SeriesCatalogClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesCatalogClientTest {
    @Test
    fun parsesStandardSeriesAndOrdinal() {
        val (series, order) = SeriesCatalogClient.parseSeriesFromTitle(
            "Mistborn: The Final Empire (Mistborn, #1)"
        )
        assertEquals("Mistborn", series)
        assertEquals(1.0, order ?: -1.0, 0.001)
    }

    @Test
    fun parsesFractionalNovellaOrdinal() {
        val (series, order) = SeriesCatalogClient.parseSeriesFromTitle(
            "Edgedancer (The Stormlight Archive, #2.5)"
        )
        assertEquals("The Stormlight Archive", series)
        assertEquals(2.5, order ?: -1.0, 0.001)
    }

    @Test
    fun handlesNoCommaBeforeHash() {
        val (series, order) = SeriesCatalogClient.parseSeriesFromTitle(
            "The Alloy of Law (Mistborn #4)"
        )
        assertEquals("Mistborn", series)
        assertEquals(4.0, order ?: -1.0, 0.001)
    }

    @Test
    fun returnsEmptyForStandalone() {
        val (series, order) = SeriesCatalogClient.parseSeriesFromTitle("Warbreaker")
        assertEquals("", series)
        assertNull(order)
    }
}
