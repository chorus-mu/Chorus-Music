# =====================================================================
# 1. Aggressive Obfuscation & Optimization (R8 Full Mode)
# =====================================================================
-optimizationpasses 5
-allowaccessmodification
-overloadaggressively
-repackageclasses ''
-mergeinterfacesaggressively
-dontusemixedcaseclassnames

# Strip source file names & line numbers in release (reduces JADX & AI decompilation hints)
-renamesourcefileattribute ""
-keepattributes !SourceFile,!LineNumberTable,!LocalVariableTable,!LocalVariableTypeTable,!MethodParameters

# Required minimal metadata for Kotlinx Serialization, Hilt, Room, and annotations
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod

# =====================================================================
# 2. Complete Log Stripping (Android Log, Timber, Kotlin println)
# =====================================================================
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

-assumenosideeffects class timber.log.Timber {
    public static void v(...);
    public static void d(...);
    public static void i(...);
    public static void w(...);
    public static void e(...);
    public static void wtf(...);
    public static timber.log.Timber$Tree tag(java.lang.String);
}

-assumenosideeffects class timber.log.Timber$Tree {
    public void v(...);
    public void d(...);
    public void i(...);
    public void w(...);
    public void e(...);
    public void wtf(...);
}

-assumenosideeffects class kotlin.io.ConsoleKt {
    public static void print(...);
    public static void println(...);
}

# =====================================================================
# 3. Surgical WebView JS Bridge Keeps (replaces overly broad package keeps)
# =====================================================================
-keepclassmembers class pushkar.chorus.music.utils.sabr.EjsNTransformSolver$SolverWebView {
    @android.webkit.JavascriptInterface public *;
}
-keepclassmembers class pushkar.chorus.music.utils.cipher.CipherWebView {
    @android.webkit.JavascriptInterface public *;
}
-keepclassmembers class pushkar.chorus.music.utils.potoken.PoTokenWebView {
    @android.webkit.JavascriptInterface public *;
}
-keepclassmembers class * {
    void resume(...);
    void resumeWithException(...);
}

# =====================================================================
# 4. Kotlinx Serialization (safe minimal keeps)
# =====================================================================
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1>$** {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclasseswithmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# =====================================================================
# 5. Serialization / DataStore / Queue Persistence / Room / Protobuf
# =====================================================================
-keep class pushkar.chorus.music.models.PersistQueue { *; }
-keep class pushkar.chorus.music.models.PersistPlayerState { *; }
-keep class pushkar.chorus.music.models.QueueData { *; }
-keep class pushkar.chorus.music.models.QueueType { *; }
-keep class pushkar.chorus.music.playback.queues.** { *; }

-keepclassmembers class * implements java.io.Serializable {
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
}

# Keep DataStore-backed preference enums (e.g., EqBandMode, EqSource, SliderStyle, PlayerStyle, LockscreenClockStyle, ClockFaceStyle)
# so R8 release optimization/enum unboxing never breaks valueOf/.name serialization.
-keep enum pushkar.chorus.music.constants.** { *; }
-keep enum pushkar.chorus.music.constants.ClockFaceStyle { *; }
-keep enum pushkar.chorus.music.constants.LockscreenClockColorMode { *; }
-keep enum pushkar.chorus.music.eq.EqFilterKind { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# =====================================================================
# 6. Native JNI & Reflection Libraries (ONNX, Ktor, NewPipe, Kuromoji, uCrop)
# =====================================================================
# ONNX Runtime JNI (used by NeuralVocalAligner) looks up Java classes/methods via FindClass/GetMethodID
-keep class ai.onnxruntime.** { *; }
-keepclassmembers class ai.onnxruntime.** { *; }

# Keep native bridge method names for JNI binding
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Ktor: keep engine & serialization plugin without disabling obfuscation for all of Ktor
-keep class io.ktor.client.engine.okhttp.** { *; }
-keep class io.ktor.serialization.kotlinx.json.** { *; }
-dontwarn io.ktor.**

-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.javascript.engine.** { *; }
-keep class javax.script.** { *; }
-keep class jdk.dynalink.** { *; }
-keep class com.atilika.kuromoji.** { *; }
-keep class com.yalantis.ucrop** { *; }
-keep interface com.yalantis.ucrop** { *; }
-keep class androidx.compose.foundation.style.** { *; }
-keepclassmembers class androidx.compose.foundation.style.** { *; }

# =====================================================================
# 7. Media3 Session & Media Notification (prevent R8 Full Mode breakage)
# =====================================================================
-keep class androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.session.MediaLibraryService { *; }
-keep class androidx.media3.session.MediaNotificationManager { *; }
-keep class androidx.media3.session.MediaNotificationManager$** { *; }
-keep class androidx.media3.session.DefaultMediaNotificationProvider { *; }
-keep class androidx.media3.session.DefaultMediaNotificationProvider$** { *; }
-keep interface androidx.media3.session.MediaNotification$Provider { *; }
-keep class androidx.media3.session.MediaNotification { *; }
-keep class androidx.media3.session.CommandButton { *; }
-keep class androidx.media3.session.SessionCommand { *; }
-keep class androidx.media.app.NotificationCompat$MediaStyle { *; }
-keep class pushkar.chorus.music.playback.MusicService { *; }
-keep class pushkar.chorus.music.playback.MediaLibrarySessionCallback { *; }
-keep class pushkar.chorus.music.playback.ChorusMediaButtonReceiver { *; }
-keep class pushkar.chorus.music.chorusmusic.updater.downloadmanager.ChorusNotificationProvider { *; }

# Suppress benign third-party warnings
-dontwarn javax.servlet.ServletContainerInitializer
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn java.beans.**
-dontwarn com.yalantis.ucrop**
-dontwarn com.google.re2j.**
-dontwarn kotlin.Metadata
-dontwarn kotlinx.metadata.**
-dontwarn kotlin.reflect.**
-dontwarn androidx.compose.foundation.style.**
