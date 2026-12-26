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

    @Test
    fun extractsFranchisePrefixesSafely() {
        assertEquals("Halo", SeriesCatalogClient.extractFranchisePrefix("Halo: First Strike"))
        assertEquals("Star Wars", SeriesCatalogClient.extractFranchisePrefix("Star Wars: Thrawn"))
        assertNull(SeriesCatalogClient.extractFranchisePrefix("The: Something"))
        assertNull(
            SeriesCatalogClient.extractFranchisePrefix(
                "All the Presidents' Wars: Twenty-Five Years of America's War on Terror"
            )
        )
        assertNull(SeriesCatalogClient.extractFranchisePrefix("Warbreaker"))
    }

    @Test
    fun parsesWikipediaNovelTableInChronologicalOrder() {
        val sampleWikitext = """
            ===Novels===
            {| class="wikitable"
            |- style="text-align: center;"
            ! Title
            ! Release date
            ! ISBN
            |-
            | colspan="3" bgcolor="#e6e9ff"|
            |- bgcolor="#F2F2F2" align="center"
            | ''[[Halo: The Fall of Reach]]''
            | October 30, 2001<ref>{{cite book|title=The Fall of Reach}}</ref>
            | 0345451325
            |-
            | ''[[Halo: The Flood]]''
            | April 1, 2003
            | 0345459210
            |-
            | ''[[Halo: First Strike]]''
            | December 2, 2003
            | 0345467817
            |-
            | ''Halo: Evolutions – Essential Tales of the Halo Universe''
            | November 24, 2009
            | 0765315734
            |}
        """.trimIndent()

        val parsed = SeriesCatalogClient.parseWikipediaNovelTable(sampleWikitext, "Halo")
        assertEquals(1.0, parsed["halo the fall of reach"]?.order ?: -1.0, 0.001)
        assertEquals(2001, parsed["halo the fall of reach"]?.publishYear)
        assertEquals(2.0, parsed["halo the flood"]?.order ?: -1.0, 0.001)
        assertEquals(3.0, parsed["halo first strike"]?.order ?: -1.0, 0.001)
        assertEquals(4.0, parsed["halo evolutions"]?.order ?: -1.0, 0.001)
        assertEquals("Halo", parsed["halo evolutions"]?.series)
        assertEquals(2009, parsed["halo evolutions"]?.publishYear)
    }
}
