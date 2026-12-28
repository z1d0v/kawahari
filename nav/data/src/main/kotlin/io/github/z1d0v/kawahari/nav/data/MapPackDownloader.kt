package io.github.z1d0v.kawahari.nav.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class DownloadProgress(
    val active: Boolean = false,
    val activeRegionId: String? = null,
    val label: String = "",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val stepIndex: Int = 0,
    val totalSteps: Int = 0,
    val error: String? = null,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    /** Smooth 0f..1f progress across all files in a multi-tile region download. */
    val overallFraction: Float
        get() {
            if (!active) return 0f
            val steps = totalSteps.coerceAtLeast(1)
            val completed = (stepIndex - 1).coerceAtLeast(0)
            return ((completed + fraction) / steps.toFloat()).coerceIn(0f, 1f)
        }

    val percentInt: Int
        get() = (overallFraction * 100f).toInt().coerceIn(0, 100)

    val sizeSummary: String
        get() {
            val doneMb = bytesDownloaded / (1024.0 * 1024.0)
            return if (totalBytes > 0L) {
                val totMb = totalBytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.1f / %.1f MB", doneMb, totMb)
            } else if (bytesDownloaded > 0L) {
                String.format(Locale.US, "%.1f MB", doneMb)
            } else {
                "Connecting…"
            }
        }
}

data class HostedPackEntry(
    val regionId: String,
    val manifestUrl: String,
    val totalBytes: Long = 0L,
    val updatedAt: String? = null,
)

data class HostedPackCatalog(
    val version: Int = 1,
    val regions: Map<String, HostedPackEntry> = emptyMap(),
)

/**
 * Streams offline region packs & BRouter routing tiles over HTTP/HTTPS with atomic temp-file swap
 * and optional SHA-256 verification.
 *
 * Resolution order for one-tap region downloads:
 * 1. Explicit custom/LAN pack server URL entered by user.
 * 2. Hosted CDN `catalog.json` (when configured in [endpoints.packCatalogUrl]) -> full offline bundle
 *    (`map.pmtiles`, `search.db`, `hazards.db`, `.rd5` routing).
 * 3. Shared cross-border BRouter `.rd5` routing tiles from [endpoints.routingTilesBaseUrl].
 */
class MapPackDownloader(
    private val packsRoot: File,
    private val endpoints: ServiceEndpoints = ServiceEndpoints(),
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val _progress = MutableStateFlow(DownloadProgress())
    val progress: StateFlow<DownloadProgress> = _progress
    private val activeCall = AtomicReference<Call?>(null)
    @Volatile
    private var cachedCatalog: HostedPackCatalog? = null

    fun cancelActiveDownload() {
        activeCall.getAndSet(null)?.cancel()
        _progress.value = DownloadProgress(active = false, label = "Download cancelled")
    }

    suspend fun downloadRegion(
        region: RegionSpec,
        customServerUrl: String? = null,
    ): Result<File> {
        val server = customServerUrl?.trim().orEmpty()
        if (server.isNotEmpty()) {
            val manifestUrl = when {
                server.endsWith(".json") -> server
                else -> "${server.trimEnd('/')}/manifest.json"
            }
            return downloadFullPackFromManifest(manifestUrl, activeRegionId = region.id)
        }
        // Check hosted CDN catalog first for full one-tap offline region bundles (.pmtiles + search.db + hazards.db + .rd5)
        if (endpoints.hasHostedPackCatalog) {
            val catalog = fetchHostedCatalog()
            val entry = catalog?.regions?.get(region.id)
            if (entry != null) {
                val res = downloadFullPackFromManifest(entry.manifestUrl, activeRegionId = region.id)
                if (res.isSuccess) return res
            }
        }
        return downloadRoutingTilesToSharedPool(region)
    }

    private suspend fun fetchHostedCatalog(): HostedPackCatalog? = withContext(Dispatchers.IO) {
        cachedCatalog?.let { return@withContext it }
        val url = endpoints.packCatalogUrl.trim()
        if (!url.startsWith("http")) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", endpoints.userAgent)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                parseCatalogJson(body, fallbackBaseUrl = url.substringBeforeLast('/')).also {
                    cachedCatalog = it
                }
            }
        }.getOrNull()
    }

    private suspend fun downloadRoutingTilesToSharedPool(region: RegionSpec): Result<File> =
        withContext(Dispatchers.IO) {
            val poolDir = File(packsRoot, MapPackManager.SHARED_ROUTING_DIR).apply { mkdirs() }
            val packManager = MapPackManager(packsRoot)
            packManager.ensureMergedRoutingDir()

            val routingBase = endpoints.routingTilesBaseUrl.trimEnd('/')
            val tileTargets = region.rd5Tiles.map { tile ->
                "$routingBase/$tile" to File(poolDir, tile)
            } + (endpoints.routingLookupsUrl to File(poolDir, "lookups.dat"))

            val pending = tileTargets.filter { (_, target) -> !target.isFile || target.length() == 0L }

            runCatching {
                val totalSteps = pending.size.coerceAtLeast(1)
                pending.forEachIndexed { idx, (url, target) ->
                    downloadSingleFile(
                        url = url,
                        target = target,
                        label = "${region.displayName} (${idx + 1}/$totalSteps) · ${target.name}",
                        activeRegionId = region.id,
                        stepIndex = idx + 1,
                        totalSteps = totalSteps,
                    )
                }
                val markerDir = File(packsRoot, region.id).apply { mkdirs() }
                File(markerDir, MapPackManager.ROUTING_MARKER_FILE).writeText(region.rd5Tiles.joinToString("\n"))

                _progress.value = DownloadProgress(
                    active = false,
                    activeRegionId = null,
                    label = "${region.displayName} offline routing ready",
                )
                poolDir
            }.onFailure { err ->
                _progress.value = DownloadProgress(
                    active = false,
                    activeRegionId = null,
                    error = err.message ?: "Download failed",
                )
            }
        }

    /**
     * Downloads an entire region pack (map.pmtiles, routing .rd5 tiles, search.db, hazards.db)
     * from a manifest.json served by `tools/map-pipeline/build_pack.py --serve` or any static host,
     * skipping files already installed with matching byte size.
     */
    suspend fun downloadFullPackFromManifest(
        manifestUrl: String,
        activeRegionId: String? = null,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = manifestUrl.substringBeforeLast('/')
            _progress.value = DownloadProgress(
                active = true,
                activeRegionId = activeRegionId,
                label = "Connecting to pack server…",
            )
            val bodyText = httpClient.newCall(
                Request.Builder().url(manifestUrl).header("User-Agent", endpoints.userAgent).build(),
            ).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code} fetching $manifestUrl" }
                resp.body?.string() ?: error("Empty manifest")
            }
            val root = JSONObject(bodyText)
            val region = root.optString("region", activeRegionId ?: "custom")
            val filesObj = root.getJSONObject("files")
            val regionDir = File(packsRoot, region).apply { mkdirs() }
            val packManager = MapPackManager(packsRoot)

            val keys = filesObj.keys().asSequence().toList().sorted()
            val pending = keys.filter { relPath ->
                val meta = filesObj.getJSONObject(relPath)
                val expectedBytes = meta.optLong("bytes", -1L)
                val target = File(regionDir, relPath)
                !(target.isFile && expectedBytes > 0L && target.length() == expectedBytes)
            }

            pending.forEachIndexed { idx, relPath ->
                val meta = filesObj.getJSONObject(relPath)
                val expectedSha = meta.optString("sha256", "").trim().takeIf { it.length == 64 }
                val target = File(regionDir, relPath)
                target.parentFile?.mkdirs()
                downloadSingleFile(
                    url = "$baseUrl/$relPath",
                    target = target,
                    label = "$region (${idx + 1}/${pending.size}) · ${target.name}",
                    activeRegionId = activeRegionId ?: region,
                    stepIndex = idx + 1,
                    totalSteps = pending.size,
                )
                if (expectedSha != null) {
                    val actual = packManager.sha256Hex(target)
                    if (!actual.equals(expectedSha, ignoreCase = true)) {
                        target.delete()
                        error("SHA-256 mismatch for ${target.name}")
                    }
                }
            }
            packManager.ensureMergedRoutingDir()
            _progress.value = DownloadProgress(
                active = false,
                activeRegionId = null,
                label = "Full $region pack synced",
            )
            regionDir
        }.onFailure { err ->
            _progress.value = DownloadProgress(
                active = false,
                activeRegionId = null,
                error = err.message ?: "Pack sync failed",
            )
        }
    }

    suspend fun downloadFileToRegion(
        regionId: String,
        relativePath: String,
        url: String,
        expectedSha256: String? = null,
    ): Result<File> = withContext(Dispatchers.IO) {
        val target = File(File(packsRoot, regionId), relativePath)
        target.parentFile?.mkdirs()
        runCatching {
            downloadSingleFile(
                url = url,
                target = target,
                label = "$regionId/$relativePath",
                activeRegionId = regionId,
                stepIndex = 1,
                totalSteps = 1,
            )
            if (!expectedSha256.isNullOrBlank()) {
                val actual = MapPackManager(packsRoot).sha256Hex(target)
                check(actual.equals(expectedSha256, ignoreCase = true)) {
                    "SHA-256 mismatch for ${target.name}: expected $expectedSha256 got $actual"
                }
            }
            _progress.value = DownloadProgress(active = false, label = "Downloaded ${target.name}")
            target
        }.onFailure { err ->
            _progress.value = DownloadProgress(active = false, error = err.message ?: "Download failed")
        }
    }

    private fun downloadSingleFile(
        url: String,
        target: File,
        label: String,
        activeRegionId: String?,
        stepIndex: Int,
        totalSteps: Int,
    ) {
        val tmp = File(target.parentFile, "${target.name}.part")
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", endpoints.userAgent)
            .build()
        val call = httpClient.newCall(req)
        activeCall.set(call)
        try {
            call.execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code} fetching $url" }
                val body = resp.body ?: error("Empty response body for $url")
                val total = body.contentLength()
                var readTotal = 0L
                val buf = ByteArray(64 * 1024)
                var lastEmitMs = 0L

                _progress.value = DownloadProgress(
                    active = true,
                    activeRegionId = activeRegionId,
                    label = label,
                    bytesDownloaded = 0L,
                    totalBytes = total,
                    stepIndex = stepIndex,
                    totalSteps = totalSteps,
                )
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastEmitMs >= 120L || (total > 0L && readTotal >= total)) {
                                lastEmitMs = nowMs
                                _progress.value = DownloadProgress(
                                    active = true,
                                    activeRegionId = activeRegionId,
                                    label = label,
                                    bytesDownloaded = readTotal,
                                    totalBytes = total,
                                    stepIndex = stepIndex,
                                    totalSteps = totalSteps,
                                )
                            }
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            check(tmp.renameTo(target)) { "Failed to commit ${target.name}" }
        } finally {
            activeCall.compareAndSet(call, null)
            if (tmp.exists() && (!target.exists() || target.length() == 0L)) {
                tmp.delete()
            }
        }
    }

    companion object {
        fun parseCatalogJson(jsonText: String, fallbackBaseUrl: String): HostedPackCatalog {
            val root = JSONObject(jsonText)
            val version = root.optInt("version", 1)
            val baseUrl = root.optString("base_url", "").trim().ifBlank { fallbackBaseUrl }.trimEnd('/')
            val regionsObj = root.optJSONObject("regions") ?: return HostedPackCatalog(version = version)
            val parsed = LinkedHashMap<String, HostedPackEntry>()
            val keys = regionsObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = regionsObj.optJSONObject(id) ?: continue
                val rawManifest = obj.optString("manifest", "").trim()
                if (rawManifest.isBlank()) continue
                val manifestUrl = if (rawManifest.startsWith("http")) rawManifest else "$baseUrl/${rawManifest.trimStart('/')}"
                parsed[id] = HostedPackEntry(
                    regionId = id,
                    manifestUrl = manifestUrl,
                    totalBytes = obj.optLong("total_bytes", 0L),
                    updatedAt = obj.optString("updated_at", "").takeIf { it.isNotBlank() },
                )
            }
            return HostedPackCatalog(version = version, regions = parsed)
        }
    }
}
