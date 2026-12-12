package pushkar.chorus.music.utils

interface ArtistVideoLookup {
    suspend fun animationUrl(song: String, artist: String): String?
}
