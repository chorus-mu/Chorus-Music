package pushkar.chorus.music.shared

actual fun platformName(): String = "Desktop ${System.getProperty("os.name")}"
