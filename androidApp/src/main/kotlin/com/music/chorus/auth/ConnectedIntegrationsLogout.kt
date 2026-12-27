package com.music.chorus.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.AccountNameKey
import pushkar.chorus.music.constants.DiscordTokenKey
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.LastFMSessionKey
import pushkar.chorus.music.constants.LastFMUsernameKey
import pushkar.chorus.music.constants.ListenBrainzEnabledKey
import pushkar.chorus.music.constants.ListenBrainzTokenKey
import pushkar.chorus.music.constants.SpotifyAccessTokenExpiresAtKey
import pushkar.chorus.music.constants.SpotifyAccessTokenKey
import pushkar.chorus.music.constants.SpotifyAccountAvatarUrlKey
import pushkar.chorus.music.constants.SpotifyAccountNameKey
import pushkar.chorus.music.constants.SpotifySpDcKey
import pushkar.chorus.music.constants.SpotifySpKeyKey
import pushkar.chorus.music.constants.YtmLinkLastSyncAtKey
import pushkar.chorus.music.constants.YtmLinkedToChorusKey
import pushkar.chorus.music.utils.dataStore

/**
 * Single source of truth for disconnecting all connected third-party integrations
 * when signing out of a Chorus account so no stale credentials remain on device.
 */
object ConnectedIntegrationsLogout {
    suspend fun clearAllIntegrations(
        context: Context,
        includeYouTubeMusic: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        app.dataStore.edit { prefs ->
            // Discord
            prefs.remove(DiscordTokenKey)
            // Last.fm
            prefs.remove(LastFMSessionKey)
            prefs.remove(LastFMUsernameKey)
            // ListenBrainz
            prefs.remove(ListenBrainzTokenKey)
            prefs[ListenBrainzEnabledKey] = false
            // Spotify
            prefs.remove(SpotifySpDcKey)
            prefs.remove(SpotifySpKeyKey)
            prefs.remove(SpotifyAccountNameKey)
            prefs.remove(SpotifyAccountAvatarUrlKey)
            prefs.remove(SpotifyAccessTokenKey)
            prefs.remove(SpotifyAccessTokenExpiresAtKey)
            // Chorus <-> YouTube Music link state
            prefs[YtmLinkedToChorusKey] = false
            prefs.remove(YtmLinkLastSyncAtKey)
            // YouTube Music session
            if (includeYouTubeMusic) {
                prefs.remove(InnerTubeCookieKey)
                prefs.remove(AccountEmailKey)
                prefs.remove(AccountNameKey)
            }
        }
        if (includeYouTubeMusic) {
            YouTube.cookie = null
            YouTube.useLoginForBrowse = false
            val _ = runCatching {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.CookieManager.getInstance().flush()
            }
        }
    }
}
