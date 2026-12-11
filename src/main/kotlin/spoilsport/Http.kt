package spoilsport

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** The Build's only way out to the network, so tests can replay recorded responses. */
fun interface Http {
    /** Returns the response body, or null if the resource doesn't exist (404). Throws on other failures. */
    fun get(url: String): String?
}

class JavaHttp(private val client: HttpClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) : Http {
    override fun get(url: String): String? {
        val request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        return when (response.statusCode()) {
            in 200..299 -> response.body()
            404 -> null
            else -> throw IllegalStateException("GET ${url.substringBefore("key=")} failed: HTTP ${response.statusCode()}")
        }
    }
}
