package pushkar.chorus.music.utils

import pushkar.chorus.music.artistvideo.ArtistVideoCanvasProvider

class ArtistVideoCanvasLookup : ArtistVideoLookup {
    override suspend fun animationUrl(song: String, artist: String): String? =
        ArtistVideoCanvasProvider.getBySongArtist(
            song = song,
            artist = artist,
        )?.preferredAnimationUrl
}
