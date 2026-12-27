package io.github.z1d0v.kawahari.nav.data

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

data class RegionPackInfo(
    val id: String,
    val displayName: String,
    val osmDate: String,
    val sizeBytes: Long,
    val hasPmTiles: Boolean,
    val hasRoutingData: Boolean,
    val hasSearchDb: Boolean,
    val hasHazardsDb: Boolean,
) {
    val isComplete: Boolean
        get() = hasPmTiles && hasRoutingData && hasSearchDb && hasHazardsDb
}

data class RegionCoverageStatus(
    val region: RegionSpec,
    val hasRouting: Boolean,
    val hasOfflineMap: Boolean,
    val hasSearchDb: Boolean,
    val hasHazardsDb: Boolean,
    val coveredByPackId: String?,
    val installedBytes: Long,
) {
    val isInstalled: Boolean
        get() = hasRouting || hasOfflineMap

    val isFullOffline: Boolean
        get() = hasRouting && hasOfflineMap && hasSearchDb
}

/**
 * Manages offline OpenStreetMap region packs on device storage:
 *   <filesDir>/packs/
 *     ├── _routing/          (shared cross-border BRouter .rd5 pool)
 *     └── <region-id>/
 *         ├── manifest.json
 *         ├── map.pmtiles
 *         ├── routing/
 *         ├── search.db
 *         └── hazards.db
 */
class MapPackManager(
    private val packsRoot: File,
) {
    val sharedRoutingDir: File
        get() = File(packsRoot, SHARED_ROUTING_DIR)

    fun listInstalledPacks(): List<RegionPackInfo> {
        if (!packsRoot.exists()) return emptyList()
        return packsRoot.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith("_") }
            ?.sortedBy { it.name }
            ?.map { dir ->
                val pmtiles = File(dir, "map.pmtiles")
                val routing = File(dir, "routing")
                val search = File(dir, "search.db")
                val hazards = File(dir, "hazards.db")
                val spec = RegionCatalog.findById(dir.name)
                val routingMarker = File(dir, ROUTING_MARKER_FILE)
                RegionPackInfo(
                    id = dir.name,
                    displayName = spec?.displayName ?: dir.name.replaceFirstChar { it.uppercase() },
                    osmDate = "local",
                    sizeBytes = directorySizeBytes(dir),
                    hasPmTiles = pmtiles.isFile && pmtiles.length() > 0L,
                    hasRoutingData = (routing.isDirectory && hasRd5Files(routing)) || routingMarker.isFile,
                    hasSearchDb = search.isFile && search.length() > 0L,
                    hasHazardsDb = hazards.isFile && hazards.length() > 0L,
                )
            }
            ?: emptyList()
    }

    fun pmTilesFile(regionId: String): File = File(File(packsRoot, regionId), "map.pmtiles")

    fun routingDir(regionId: String): File = File(File(packsRoot, regionId), "routing")

    fun searchDbFile(regionId: String): File = File(File(packsRoot, regionId), "search.db")

    fun hazardsDbFile(regionId: String): File = File(File(packsRoot, regionId), "hazards.db")

    fun allPmTilesFiles(): List<File> = listInstalledPacks()
        .filter { it.hasPmTiles }
        .map { pmTilesFile(it.id) }

    fun allSearchDbFiles(): List<File> = listInstalledPacks()
        .filter { it.hasSearchDb }
        .map { searchDbFile(it.id) }

    fun allHazardsDbFiles(): List<File> = listInstalledPacks()
        .filter { it.hasHazardsDb }
        .map { hazardsDbFile(it.id) }

    fun firstAvailablePmTiles(): File? = allPmTilesFiles().firstOrNull()

    /**
     * Returns a single unified BRouter segments directory containing all installed .rd5 tiles
     * across every installed country/region so cross-border routing works seamlessly.
     */
    fun firstAvailableRoutingDir(): File? {
        val candidateDirs = buildList {
            if (sharedRoutingDir.isDirectory && hasRd5Files(sharedRoutingDir)) {
                add(sharedRoutingDir)
            }
            if (packsRoot.isDirectory) {
                packsRoot.listFiles()
                    ?.filter { it.isDirectory && !it.name.startsWith("_") }
                    ?.sortedBy { it.name }
                    ?.forEach { packDir ->
                        val rDir = File(packDir, "routing")
                        if (rDir.isDirectory && hasRd5Files(rDir)) {
                            add(rDir)
                        }
                    }
            }
        }

        if (candidateDirs.isEmpty()) return null
        if (candidateDirs.size == 1) return candidateDirs.first()

        // Multiple regions installed: expose all .rd5 files inside packs/_routing via symlink (or copy fallback)
        return ensureMergedRoutingDir(candidateDirs)
    }

    fun ensureMergedRoutingDir(sourceDirs: List<File>? = null): File {
        val pool = sharedRoutingDir.apply { mkdirs() }
        val dirs = sourceDirs ?: buildList {
            if (packsRoot.isDirectory) {
                packsRoot.listFiles()
                    ?.filter { it.isDirectory && !it.name.startsWith("_") }
                    ?.forEach { packDir ->
                        val rDir = File(packDir, "routing")
                        if (rDir.isDirectory) add(rDir)
                    }
            }
        }
        for (dir in dirs) {
            if (dir.canonicalPath == pool.canonicalPath) continue
            dir.listFiles()?.forEach { src ->
                if (!src.isFile) return@forEach
                if (src.extension != "rd5" && src.name != "lookups.dat") return@forEach
                val dst = File(pool, src.name)
                if (dst.exists() && dst.length() > 0L) return@forEach
                runCatching {
                    Files.createSymbolicLink(dst.toPath(), src.toPath())
                }.onFailure {
                    runCatching { src.copyTo(dst, overwrite = true) }
                }
            }
        }
        return pool
    }

    fun firstAvailableSearchDb(): File? = allSearchDbFiles().firstOrNull()

    fun firstAvailableHazardsDb(): File? = allHazardsDbFiles().firstOrNull()

    fun statusFor(region: RegionSpec): RegionCoverageStatus {
        val installedPacksById = listInstalledPacks().associateBy { it.id.lowercase() }
        val availableRd5 = allInstalledRd5Files()
        val candidateIds = listOf(region.id) + region.coveredByCompositeIds

        val matchingPack = candidateIds.firstNotNullOfOrNull { id ->
            installedPacksById[id.lowercase()]?.takeIf {
                it.hasPmTiles || it.hasSearchDb || it.hasHazardsDb || it.hasRoutingData
            }
        }

        val hasOfflineMap = candidateIds.any { id -> installedPacksById[id.lowercase()]?.hasPmTiles == true }
        val hasSearchDb = candidateIds.any { id -> installedPacksById[id.lowercase()]?.hasSearchDb == true }
        val hasHazardsDb = candidateIds.any { id -> installedPacksById[id.lowercase()]?.hasHazardsDb == true }
        val hasAllRd5 = region.rd5Tiles.isNotEmpty() && region.rd5Tiles.all { it in availableRd5 }

        val installedBytes = when {
            installedPacksById[region.id]?.let { it.hasPmTiles || it.hasSearchDb } == true ->
                installedPacksById[region.id]!!.sizeBytes
            matchingPack != null && (matchingPack.hasPmTiles || matchingPack.hasSearchDb) ->
                matchingPack.sizeBytes
            hasAllRd5 ->
                region.rd5Tiles.sumOf { tile -> availableRd5[tile]?.length() ?: 0L }
            else -> 0L
        }

        val coveredBy = when {
            matchingPack != null -> matchingPack.id
            hasAllRd5 -> SHARED_ROUTING_DIR
            else -> null
        }

        return RegionCoverageStatus(
            region = region,
            hasRouting = hasAllRd5,
            hasOfflineMap = hasOfflineMap,
            hasSearchDb = hasSearchDb,
            hasHazardsDb = hasHazardsDb,
            coveredByPackId = coveredBy,
            installedBytes = installedBytes,
        )
    }

    fun allRegionStatuses(): List<RegionCoverageStatus> {
        val catalogIds = RegionCatalog.worldRegions.map { it.id.lowercase() }.toSet()
        val dynamicGridSpecs = listInstalledPacks()
            .filter { it.id.lowercase() !in catalogIds && it.id.startsWith("grid_", ignoreCase = true) }
            .mapNotNull { RegionCatalog.findById(it.id) }
        return (RegionCatalog.worldRegions + dynamicGridSpecs).map { statusFor(it) }
    }

    fun missingRegionsForRoute(crossedRegions: List<RegionSpec>): List<RegionSpec> =
        crossedRegions.filter { !statusFor(it).hasRouting }

    fun totalUsedBytes(): Long {
        if (!packsRoot.exists()) return 0L
        return directorySizeBytes(packsRoot)
    }

    fun deletePack(regionId: String): Boolean = File(packsRoot, regionId).deleteRecursively()

    /**
     * Deletes a single region's pack and cleans up any shared .rd5 tiles in packs/_routing/
     * that are not required by any other remaining installed region.
     */
    fun deleteRegion(region: RegionSpec): Boolean {
        var deletedAnything = false
        val ownDir = File(packsRoot, region.id)
        if (ownDir.exists()) {
            deletedAnything = ownDir.deleteRecursively() || deletedAnything
        }

        if (sharedRoutingDir.isDirectory) {
            // Determine which tiles are still needed by other installed regions
            val retainedTiles = mutableSetOf<String>()
            val allKnown = RegionCatalog.worldRegions +
                listInstalledPacks().mapNotNull { RegionCatalog.findById(it.id) }
            for (other in allKnown.distinctBy { it.id }) {
                if (other.id == region.id) continue
                val otherDir = File(packsRoot, other.id)
                val otherExplicit = otherDir.isDirectory && (
                    File(otherDir, ROUTING_MARKER_FILE).isFile ||
                        hasRd5Files(File(otherDir, "routing"))
                    )
                if (otherExplicit) {
                    retainedTiles.addAll(other.rd5Tiles)
                }
            }
            for (tile in region.rd5Tiles) {
                if (tile !in retainedTiles) {
                    val f = File(sharedRoutingDir, tile)
                    if (f.exists() && f.delete()) {
                        deletedAnything = true
                    }
                }
            }
        }
        return deletedAnything
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun allInstalledRd5Files(): Map<String, File> {
        val result = LinkedHashMap<String, File>()
        if (sharedRoutingDir.isDirectory) {
            sharedRoutingDir.listFiles { f -> f.isFile && f.extension == "rd5" && f.length() > 0L }
                ?.forEach { result[it.name] = it }
        }
        if (packsRoot.isDirectory) {
            packsRoot.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith("_") }
                ?.forEach { packDir ->
                    val rDir = File(packDir, "routing")
                    if (rDir.isDirectory) {
                        rDir.listFiles { f -> f.isFile && f.extension == "rd5" && f.length() > 0L }
                            ?.forEach { result.putIfAbsent(it.name, it) }
                    }
                }
        }
        return result
    }

    private fun hasRd5Files(dir: File): Boolean =
        dir.listFiles { f -> f.isFile && f.extension == "rd5" && f.length() > 0L }?.isNotEmpty() == true

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (Files.isSymbolicLink(file.toPath())) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
    }

    companion object {
        const val SHARED_ROUTING_DIR = "_routing"
        const val ROUTING_MARKER_FILE = "routing.installed"
    }
}
