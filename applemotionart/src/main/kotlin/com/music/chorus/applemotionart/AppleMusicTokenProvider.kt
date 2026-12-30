package pushkar.chorus.music.applemotionart

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object AppleMusicTokenProvider {
    @Volatile
    private var cachedToken: String? = null
    private val mutex = Mutex()

    private val httpClient = HttpClient(OkHttp) {
        expectSuccess = true
    }

    fun invalidateToken() {
        cachedToken = null
    }

    suspend fun getToken(): String {
        return mutex.withLock {
            cachedToken?.let { return@withLock it }
            val hosts = listOf("https://music.apple.com", "https://beta.music.apple.com")
            val indexJsRegex = Regex("""src="(/assets/index[^"]+\.js)"""")
            val tokenRegex = Regex("""eyJ[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+""")

            for (baseUrl in hosts) {
                try {
                    val htmlBody = httpClient.get(baseUrl).bodyAsText()
                    val match = indexJsRegex.find(htmlBody) ?: continue
                    val indexJsUri = match.groupValues[1]

                    val indexJsBody = httpClient.get("$baseUrl$indexJsUri").bodyAsText()
                    val tokenMatch = tokenRegex.find(indexJsBody) ?: continue

                    val token = tokenMatch.value
                    cachedToken = token
                    return@withLock token
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6IldlYlBsYXlLaWQifQ.eyJpc3MiOiJBTVBXZWJQbGF5IiwiaWF0IjoxNzc0NDU2MzgyLCJleHAiOjE3ODE3MTM5ODIsInJvb3RfaHR0cHNfb3JpZ2luIjpbImFwcGxlLmNvbSJdfQ.4n8qYF4qa18sL1E0G9A3qX35cD8wQ-IJcS9Bh8ZT8JV_yLBtVq46B-9-2ZS3EvWHuw3yK9BYFYAhAdTaDm38vQ"
        }
    }
}
