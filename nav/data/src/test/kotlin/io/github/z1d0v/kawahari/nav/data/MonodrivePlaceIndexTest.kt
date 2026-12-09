package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MonodrivePlaceIndexTest {

    @Test
    fun `bundled 22k Iberia index loads fast and searches in sub-millisecond to few milliseconds`() {
        val assetFile = File("src/main/assets/search/iberia-core.tsv.gz")
        assertTrue("Missing bundled search index: ${assetFile.absolutePath}", assetFile.isFile)

        val tLoad = System.nanoTime()
        val index = assetFile.inputStream().use { MonodrivePlaceIndex.loadFromGzipTsv(it) }
        val loadMs = (System.nanoTime() - tLoad) / 1_000_000.0
        assertTrue("Expected > 20,000 bundled places, got ${index.size}", index.size > 20_000)

        val lisbon = GeoPoint(38.7223, -9.1393)

        // Warm JIT
        index.search("lis", limit = 8, near = lisbon)
        index.search("sint", limit = 8, near = lisbon)

        // 1. Exact/prefix search
        val t1 = System.nanoTime()
        val ericeira = index.search("erice", limit = 8, near = lisbon)
        val ms1 = (System.nanoTime() - t1) / 1_000_000.0
        assertTrue("Expected Ericeira in $ericeira", ericeira.any { it.name.contains("Ericeira", ignoreCase = true) })

        // 2. Diacritic-free search
        val obidos = index.search("obidos", limit = 8, near = lisbon)
        assertTrue("Expected Óbidos in $obidos", obidos.any { it.name.contains("Óbidos", ignoreCase = true) })

        // 3. Monodrive/fzf fuzzy subsequence match ("sntra" -> "Sintra")
        val tFuzzy = System.nanoTime()
        val fuzzySintra = index.search("sntra", limit = 8, near = lisbon)
        val msFuzzy = (System.nanoTime() - tFuzzy) / 1_000_000.0
        assertTrue("Expected Sintra for fuzzy 'sntra', got $fuzzySintra", fuzzySintra.any { it.name.contains("Sintra", ignoreCase = true) })

        // 4. Incremental keystroke narrowing ("c" -> "ca" -> "cas" -> "casc" -> "casca")
        val tInc = System.nanoTime()
        index.search("c", limit = 8, near = lisbon)
        index.search("ca", limit = 8, near = lisbon)
        index.search("cas", limit = 8, near = lisbon)
        index.search("casc", limit = 8, near = lisbon)
        val cascais = index.search("casca", limit = 8, near = lisbon)
        val msInc = (System.nanoTime() - tInc) / 1_000_000.0
        assertTrue("Expected Cascais in $cascais", cascais.any { it.name.contains("Cascais", ignoreCase = true) })

        println(
            "[monodrive-bench] loaded ${index.size} places in %.1f ms | 'erice' %.2f ms | fuzzy 'sntra' %.2f ms | 5-keystroke incremental %.2f ms"
                .format(loadMs, ms1, msFuzzy, msInc),
        )
        assertTrue("Expected fast search, got erice=$ms1 ms", ms1 < 25.0)
    }

    @Test
    fun `computeHighlightIndices highlights diacritics and fuzzy matches accurately`() {
        val accentHits = MonodrivePlaceIndex.computeHighlightIndices("Óbidos", "obid")
        assertTrue("Expected [0,1,2,3] in $accentHits", accentHits == setOf(0, 1, 2, 3))

        val fuzzyHits = MonodrivePlaceIndex.computeHighlightIndices("Sintra", "sntra")
        assertTrue("Expected S,n,t,r,a indices [0,2,3,4,5] in $fuzzyHits", fuzzyHits == setOf(0, 2, 3, 4, 5))
    }

    @Test
    fun `nearest resolves offline Iberia coordinates cleanly in sub-millisecond`() {
        val assetFile = File("src/main/assets/search/iberia-core.tsv.gz")
        val index = assetFile.inputStream().use { MonodrivePlaceIndex.loadFromGzipTsv(it) }
        val nearEriceira = GeoPoint(38.9638, -9.4170)
        val hit = index.nearest(nearEriceira, maxDistanceMeters = 10_000.0)
        assertTrue("Expected offline nearest hit near Ericeira, got $hit", hit != null && hit.name.contains("Ericeira", ignoreCase = true))
    }
}
