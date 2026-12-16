package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class MonodrivePlaceIndexTest {

    private fun buildSampleIndex(): MonodrivePlaceIndex {
        val tsv = """
            Andermatt	town·Switzerland	4663600	859360	78
            Chamonix	town·France	4592370	686940	84
            Cortina d'Ampezzo	town·Italy	4654050	1213570	85
            Furka Pass	pass·Switzerland	4657260	841500	86
            Innsbruck	city·Austria	4726920	1140410	88
            München	city·Germany	4813510	1158200	96
            Stelvio Pass	pass·Italy	4652860	1045300	88
            Zürich	city·Switzerland	4737690	854170	96
        """.trimIndent()
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(tsv.toByteArray(Charsets.UTF_8)) }
        return MonodrivePlaceIndex.loadFromGzipTsv(ByteArrayInputStream(baos.toByteArray()))
    }

    @Test
    fun `in-RAM index supports prefix, diacritic-free, fuzzy subsequence, and nearest lookup`() {
        val index = buildSampleIndex()
        val zurich = GeoPoint(47.3769, 8.5417)

        val exact = index.search("ander", limit = 8, near = zurich)
        assertTrue("Expected Andermatt in $exact", exact.any { it.name.contains("Andermatt", ignoreCase = true) })

        val diacriticFree = index.search("munchen", limit = 8, near = zurich)
        assertTrue("Expected München in $diacriticFree", diacriticFree.any { it.name.contains("München", ignoreCase = true) })

        val fuzzy = index.search("stlvo", limit = 8, near = zurich)
        assertTrue("Expected Stelvio Pass in $fuzzy", fuzzy.any { it.name.contains("Stelvio", ignoreCase = true) })

        val nearAndermatt = index.nearest(GeoPoint(46.6350, 8.5940), maxDistanceMeters = 5_000.0)
        assertTrue("Expected nearest hit Andermatt, got $nearAndermatt", nearAndermatt != null && nearAndermatt.name.contains("Andermatt"))
    }

    @Test
    fun `computeHighlightIndices highlights diacritics and fuzzy matches accurately`() {
        val accentHits = MonodrivePlaceIndex.computeHighlightIndices("Zürich", "zuri")
        assertTrue("Expected [0,1,2,3] in $accentHits", accentHits == setOf(0, 1, 2, 3))

        val fuzzyHits = MonodrivePlaceIndex.computeHighlightIndices("Stelvio", "stlvo")
        assertTrue("Expected S,t,l,v,o indices [0,1,3,4,6] in $fuzzyHits", fuzzyHits == setOf(0, 1, 3, 4, 6))
    }
}
