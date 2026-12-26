package pushkar.chorus.music.ui.utils

import android.util.LruCache

data class PageHeroSeed(
    val id: String,
    val title: String? = null,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
)

/**
 * Tiny bounded in-memory seed store carrying card metadata (title, subtitle, thumbnail)
 * across navigation so Album, Artist, and Playlist heroes render immediately on frame 1
 * instead of flashing a full-screen skeleton while the full page fetches.
 */
object PageHeroSeedStore {
    private val cache = LruCache<String, PageHeroSeed>(32)

    fun record(
        id: String?,
        title: String? = null,
        subtitle: String? = null,
        thumbnailUrl: String? = null,
    ) {
        val key = id?.takeIf { it.isNotBlank() } ?: return
        val existing = cache.get(key)
        cache.put(
            key,
            PageHeroSeed(
                id = key,
                title = title?.takeIf { it.isNotBlank() } ?: existing?.title,
                subtitle = subtitle?.takeIf { it.isNotBlank() } ?: existing?.subtitle,
                thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
            ),
        )
    }

    fun get(id: String?): PageHeroSeed? {
        val key = id?.takeIf { it.isNotBlank() } ?: return null
        return cache.get(key)
    }
}
