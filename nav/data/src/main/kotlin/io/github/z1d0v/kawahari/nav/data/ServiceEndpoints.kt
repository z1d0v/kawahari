package io.github.z1d0v.kawahari.nav.data

/**
 * Centralized remote service configuration so open-source builds can use community open-data servers
 * while commercial / Google Play builds can point cleanly at self-hosted Photon + CDN infrastructure
 * (Cloudflare R2 / S3 / Hetzner) with zero hardcoded public Nominatim dependencies.
 */
data class ServiceEndpoints(
    /** Self-hosted Photon base URL (e.g. "https://geocode.kawahari.example"). Blank = community fallback. */
    val photonBaseUrl: String = "",
    /** When false (commercial builds with dedicated Photon), never calls public OSM Nominatim / Komoot demo servers. */
    val allowPublicCommunityFallback: Boolean = true,
    val nominatimBaseUrl: String = DEFAULT_NOMINATIM_BASE,
    val publicPhotonBaseUrl: String = DEFAULT_PUBLIC_PHOTON_BASE,
    /** Base URL serving BRouter `.rd5` segments (self-hosted CDN mirror or brouter.de). */
    val routingTilesBaseUrl: String = DEFAULT_ROUTING_TILES_BASE,
    val routingLookupsUrl: String = DEFAULT_ROUTING_LOOKUPS_URL,
    /** Optional global hosted offline-pack catalog URL (`catalog.json`) serving full .pmtiles + search.db + hazards.db bundles. */
    val packCatalogUrl: String = "",
    val onlineTileJsonUrl: String = DEFAULT_ONLINE_TILEJSON_URL,
    val onlineGlyphsUrl: String = DEFAULT_ONLINE_GLYPHS_URL,
    val userAgent: String = DEFAULT_USER_AGENT,
) {
    val hasDedicatedGeocoder: Boolean
        get() = photonBaseUrl.trim().startsWith("http")

    val hasHostedPackCatalog: Boolean
        get() = packCatalogUrl.trim().startsWith("http")

    companion object {
        const val DEFAULT_NOMINATIM_BASE = "https://nominatim.openstreetmap.org"
        const val DEFAULT_PUBLIC_PHOTON_BASE = "https://photon.komoot.io"
        const val DEFAULT_ROUTING_TILES_BASE = "https://brouter.de/brouter/segments4"
        const val DEFAULT_ROUTING_LOOKUPS_URL = "https://raw.githubusercontent.com/abrensch/brouter/master/misc/profiles2/lookups.dat"
        const val DEFAULT_ONLINE_TILEJSON_URL = "https://tiles.openfreemap.org/planet"
        const val DEFAULT_ONLINE_GLYPHS_URL = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"
        const val DEFAULT_USER_AGENT = "Kawahari-Android/1.1 (+https://github.com/z1d0v/kawahari)"
    }
}
