package pushkar.chorus.music.models

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import kotlin.test.Test
import kotlin.test.assertEquals

class PersistPlayerStateSerialTest {
    @Test
    fun serialVersionUidIsPinned() {
        assertEquals(
            -7921033973424997752L,
            ObjectStreamClass.lookup(PersistPlayerState::class.java).serialVersionUID,
        )
    }

    @Test
    fun survivesJavaSerializationRoundTrip() {
        val state = PersistPlayerState(
            playWhenReady = true,
            repeatMode = 2,
            shuffleModeEnabled = true,
            volume = 0.5f,
            currentPosition = 123_456L,
            currentMediaItemIndex = 7,
            playbackState = 3,
            timestamp = 1_765_500_000_000L,
        )
        val bytes = ByteArrayOutputStream().also { out -> ObjectOutputStream(out).use { it.writeObject(state) } }.toByteArray()
        val read = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as PersistPlayerState }
        assertEquals(state, read)
    }
}
