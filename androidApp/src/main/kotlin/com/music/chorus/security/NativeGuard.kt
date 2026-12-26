package pushkar.chorus.music.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import pushkar.chorus.music.BuildConfig
import java.io.File
import java.security.MessageDigest

/**
 * Runtime Application Self-Protection (RASP) helper.
 * Uses libchorus_guard.so (with dynamic JNI registration and XOR-obfuscated strings)
 * when built with NDK/CMake, and safely falls back to pure-Kotlin checks otherwise.
 */
object NativeGuard {
    const val FLAG_DEBUGGER = 1 shl 0
    const val FLAG_FRIDA_PORT = 1 shl 1
    const val FLAG_FRIDA_MAPS = 1 shl 2
    const val FLAG_ROOT = 1 shl 3
    const val FLAG_BAD_SIG = 1 shl 4

    // Optional: pin release keystore SHA-256 hex digest (uppercase, no colons).
    private const val EXPECTED_RELEASE_CERT_SHA256 = "REPLACE_WITH_RELEASE_CERT_SHA256"

    private val nativeLoaded: Boolean = try {
        System.loadLibrary("chorus_guard")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    @JvmStatic
    private external fun nativeIntegrityFlags(signatureValid: Boolean): Int

    /**
     * Always returns 0 in DEBUG builds so local development and testing are never blocked.
     * In RELEASE builds, call off the main thread during startup or before sensitive calls.
     */
    fun checkIntegrity(context: Context): Int {
        if (BuildConfig.DEBUG) return 0
        val sigOk = verifySigningCertificate(context)
        var flags = if (nativeLoaded) {
            runCatching { nativeIntegrityFlags(sigOk) }.getOrDefault(kotlinIntegrityFlags(sigOk))
        } else {
            kotlinIntegrityFlags(sigOk)
        }
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            flags = flags or FLAG_DEBUGGER
        }
        return flags
    }

    fun isCompromised(context: Context): Boolean = checkIntegrity(context) != 0

    private fun kotlinIntegrityFlags(signatureValid: Boolean): Int {
        var flags = 0
        if (!signatureValid) flags = flags or FLAG_BAD_SIG
        val suPaths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su"
        )
        if (suPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            flags = flags or FLAG_ROOT
        }
        val mapsContainsFrida = runCatching {
            File("/proc/self/maps").useLines { lines ->
                lines.any { line ->
                    line.contains("frida-agent") ||
                        line.contains("frida-gadget") ||
                        line.contains("gum-js-loop")
                }
            }
        }.getOrDefault(false)
        if (mapsContainsFrida) {
            flags = flags or FLAG_FRIDA_MAPS
        }
        return flags
    }

    @Suppress("DEPRECATION")
    private fun verifySigningCertificate(context: Context): Boolean {
        if (EXPECTED_RELEASE_CERT_SHA256.startsWith("REPLACE_")) return true
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                info.signingInfo?.let {
                    if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            } ?: return false

            signatures.any { sig ->
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                val hex = digest.joinToString("") { "%02X".format(it) }
                hex == EXPECTED_RELEASE_CERT_SHA256
            }
        } catch (_: Exception) {
            false
        }
    }
}
