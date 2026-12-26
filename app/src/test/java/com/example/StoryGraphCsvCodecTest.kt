package com.example

import com.example.data.local.StoryGraphCsvCodec
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryGraphCsvCodecTest {

    @Test
    fun roundTripOfficialStoryGraphCsv() {
        val csv = """
            Title,Authors,Contributors,ISBN/UID,Format,Read Status,Date Added,Last Date Read,Dates Read,Read Count,Moods,Pace,Character- or Plot-Driven?,Strong Character Development?,Loveable Characters?,Diverse Characters?,Flawed Characters?,Star Rating,Review,Content Warnings,Content Warning Description,Tags,Owned?
            "Piranesi","Susanna Clarke","","9781635575637","print","read","2025/01/10","2025/01/18","2025/01/10-2025/01/18","1","mysterious, reflective","slow","Character","Yes","Yes","No","Yes","4.75","A haunting, unforgettable labyrinth.
            Loved every page.","Isolation","","favorites, myth","Yes"
            "Project Hail Mary","Andy Weir","","9780593135204","audio","currently-reading","2026/02/01","","","0","adventurous, funny","fast","","","","","","","" ,"","","scifi","No"
        """.trimIndent()

        val parsed = StoryGraphCsvCodec.parseCsv(csv)
        assertEquals(2, parsed.size)

        val piranesi = parsed[0]
        assertEquals("Piranesi", piranesi.title)
        assertEquals("Susanna Clarke", piranesi.authors)
        assertEquals("9781635575637", piranesi.isbnUid)
        assertEquals(BookFormat.PRINT, piranesi.formatEnum)
        assertEquals(ReadStatus.READ, piranesi.statusEnum)
        assertEquals(4.75, piranesi.starRating!!, 0.001)
        assertEquals(listOf("mysterious", "reflective"), piranesi.moodList)
        assertEquals("slow", piranesi.pace)
        assertTrue(piranesi.review.contains("\nLoved every page."))
        assertTrue(piranesi.owned)

        val exported = StoryGraphCsvCodec.exportCsv(parsed)
        val reparsed = StoryGraphCsvCodec.parseCsv(exported)
        assertEquals(2, reparsed.size)
        assertEquals(piranesi.title, reparsed[0].title)
        assertEquals(piranesi.starRating, reparsed[0].starRating)
        assertEquals(piranesi.review, reparsed[0].review)
        assertEquals(piranesi.moods, reparsed[0].moods)
    }
}
