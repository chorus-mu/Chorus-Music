package pushkar.chorus.music.security

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient

/**
 * Optional SPKI certificate pinning helper for Chorus sync-server clients.
 * Replace placeholder hashes with real primary + backup intermediate SPKI SHA-256 digests
 * before enabling pinning for store rollouts:
 * openssl s_client -connect chorus-sync.chorus-music.workers.dev:443 \
 *   | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der \
 *   | openssl dgst -sha256 -binary | openssl enc -base64
 */
object PinnedOkHttp {
    private const val SYNC_HOST = "chorus-sync.chorus-music.workers.dev"
    private const val PRIMARY_PIN = "sha256/REPLACE_WITH_PRIMARY_SPKI_SHA256_BASE64="
    private const val BACKUP_PIN = "sha256/REPLACE_WITH_BACKUP_INTERMEDIATE_SPKI_SHA256_BASE64="

    fun applySyncPins(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        if (PRIMARY_PIN.contains("REPLACE_") || BACKUP_PIN.contains("REPLACE_")) {
            return builder
        }
        val pinner = CertificatePinner.Builder()
            .add(SYNC_HOST, PRIMARY_PIN, BACKUP_PIN)
            .build()
        return builder.certificatePinner(pinner)
    }
}
