package com.example

import com.example.data.model.BookEntity
import com.example.ui.screens.formatSeriesAuthors
import com.example.ui.screens.groupBySeriesShelves
import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesShelfGroupingTest {
    @Test
    fun formatsOneTwoAndVariousAuthors() {
        val single = listOf(
            BookEntity(id = 1, title = "The Final Empire", authors = "Brandon Sanderson", series = "Mistborn", seriesOrder = 1.0),
            BookEntity(id = 2, title = "The Well of Ascension", authors = "brandon sanderson", series = "Mistborn", seriesOrder = 2.0)
        )
        assertEquals("Brandon Sanderson", formatSeriesAuthors(single))

        val dual = listOf(
            BookEntity(id = 3, title = "Skyward", authors = "Brandon Sanderson", series = "Skyward", seriesOrder = 1.0),
            BookEntity(id = 4, title = "Sunreach", authors = "Brandon Sanderson, Janci Patterson", series = "Skyward", seriesOrder = 2.1)
        )
        assertEquals("Brandon Sanderson, Janci Patterson", formatSeriesAuthors(dual))

        val several = listOf(
            BookEntity(id = 5, title = "The Fall of Reach", authors = "Eric Nylund", series = "Halo", seriesOrder = 1.0),
            BookEntity(id = 6, title = "The Flood", authors = "William C. Dietz", series = "Halo", seriesOrder = 2.0),
            BookEntity(id = 7, title = "Contact Harvest", authors = "Joseph Staten", series = "Halo", seriesOrder = 5.0)
        )
        assertEquals("Various", formatSeriesAuthors(several))
    }

    @Test
    fun groupsBySeriesAlphabeticallyIgnoringLeadingArticlesAndStandaloneLast() {
        val books = listOf(
            BookEntity(id = 1, title = "Warbreaker", authors = "Brandon Sanderson"),
            BookEntity(id = 2, title = "Words of Radiance", authors = "Brandon Sanderson", series = "The Stormlight Archive", seriesOrder = 2.0),
            BookEntity(id = 3, title = "The Way of Kings", authors = "Brandon Sanderson", series = "Stormlight Archive", seriesOrder = 1.0),
            BookEntity(id = 4, title = "The Fall of Reach", authors = "Eric Nylund", series = "Halo", seriesOrder = 1.0),
            BookEntity(id = 5, title = "The Flood", authors = "William C. Dietz", series = "Halo", seriesOrder = 2.0),
            BookEntity(id = 6, title = "Contact Harvest", authors = "Joseph Staten", series = "Halo", seriesOrder = 3.0)
        )

        val shelves = groupBySeriesShelves(books)
        assertEquals(listOf("Halo", "The Stormlight Archive", "Standalone"), shelves.map { it.title })
        assertEquals("Various", shelves[0].authorSummary)
        assertEquals("Brandon Sanderson", shelves[1].authorSummary)
        assertEquals(listOf("The Way of Kings", "Words of Radiance"), shelves[1].books.map { it.title })
    }
}
