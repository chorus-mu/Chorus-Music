package pushkar.chorus.music.utils

import android.content.Context
import java.io.File

class AndroidConnectivityCheck(
    private val context: Context,
) : ConnectivityCheck {

    override fun isCurrentlyConnected(): Boolean = NetworkConnectivityObserver(context).isCurrentlyConnected()
}

class AndroidAppDirectories(
    private val context: Context,
) : AppDirectories {
    override val cacheDir: File
        get() = context.cacheDir
}
