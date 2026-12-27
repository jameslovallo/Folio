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

    @Test
    fun unifiesMultiAuthorFranchiseSubSeriesAndUntaggedColonTitles() {
        val allBooks = listOf(
            BookEntity(id = 1, title = "Halo: The Fall of Reach", authors = "Eric Nylund", series = "Halo", seriesId = "Q3126185", seriesOrder = 1.0, readStatus = "read"),
            BookEntity(id = 2, title = "Halo: First Strike", authors = "Eric Nylund", firstPublishYear = 2003, readStatus = "read"),
            BookEntity(id = 3, title = "Halo: Cryptum", authors = "Greg Bear", series = "Halo: The Forerunner Saga", seriesOrder = 1.0, firstPublishYear = 2011, readStatus = "read"),
            BookEntity(id = 4, title = "Halo: New Blood", authors = "Matt Forbeck", series = "Halo", seriesOrder = 15.0, firstPublishYear = 2015, readStatus = "read"),
            BookEntity(id = 5, title = "Halo: Fractures", authors = "Troy Denning, Kelly Gay", firstPublishYear = 2016, readStatus = "read"),
            BookEntity(id = 6, title = "Halo: Renegades", authors = "Kelly Gay", series = "Halo", seriesOrder = 26.0, firstPublishYear = 2019, readStatus = "to-read"),
            BookEntity(id = 7, title = "Halo: Parasite's Wake", authors = "Tim Lebbon", firstPublishYear = 2026, readStatus = "to-read"),
            BookEntity(id = 8, title = "Stolen Focus: Why You Can't Pay Attention", authors = "Johann Hari", readStatus = "to-read")
        )

        val readShelves = groupBySeriesShelves(
            books = allBooks.filter { it.readStatus == "read" },
            libraryContext = allBooks
        )
        assertEquals(listOf("Halo"), readShelves.map { it.title })
        assertEquals("Various", readShelves[0].authorSummary)
        assertEquals(5, readShelves[0].books.size)

        val toReadShelves = groupBySeriesShelves(
            books = allBooks.filter { it.readStatus == "to-read" },
            libraryContext = allBooks
        )
        assertEquals(listOf("Halo", "Standalone"), toReadShelves.map { it.title })
        assertEquals("Kelly Gay, Tim Lebbon", toReadShelves[0].authorSummary)
        assertEquals(listOf("Halo: Renegades", "Halo: Parasite's Wake"), toReadShelves[0].books.map { it.title })
        assertEquals(listOf("Stolen Focus: Why You Can't Pay Attention"), toReadShelves[1].books.map { it.title })
    }

    @Test
    fun keepsOneShelfWhenSeriesIdsAreMissingOrDiffer() {
        val books = listOf(
            BookEntity(id = 1, title = "Storm Front", authors = "Jim Butcher", series = "The Dresden Files", seriesOrder = 1.0),
            BookEntity(id = 2, title = "Fool Moon", authors = "Jim Butcher", series = "The Dresden Files", seriesOrder = 2.0),
            BookEntity(id = 3, title = "Grave Peril", authors = "Jim Butcher", series = "Dresden Files", seriesId = "Q2307373", seriesOrder = 3.0),
            BookEntity(id = 4, title = "Day Off", authors = "Jim Butcher", series = "The Dresden Files", seriesOrder = 10.1)
        )

        val shelves = groupBySeriesShelves(books)
        assertEquals(listOf("The Dresden Files"), shelves.map { it.title })
        assertEquals(4, shelves[0].books.size)
    }

    @Test
    fun groupsThreePlusUntaggedFranchiseBooksEvenWithoutSeedSeriesTag() {
        val books = listOf(
            BookEntity(id = 1, title = "Halo: First Strike", authors = "Eric Nylund", firstPublishYear = 2003),
            BookEntity(id = 2, title = "Halo: Ghosts of Onyx", authors = "Eric Nylund", firstPublishYear = 2006),
            BookEntity(id = 3, title = "Halo: The Cole Protocol", authors = "Tobias S. Buckell", firstPublishYear = 2008),
            BookEntity(id = 4, title = "Halo: Last Light", authors = "Troy Denning", firstPublishYear = 2015)
        )

        val shelves = groupBySeriesShelves(books)
        assertEquals(listOf("Halo"), shelves.map { it.title })
        assertEquals("Various", shelves[0].authorSummary)
        assertEquals(
            listOf("Halo: First Strike", "Halo: Ghosts of Onyx", "Halo: The Cole Protocol", "Halo: Last Light"),
            shelves[0].books.map { it.title }
        )
    }
}
