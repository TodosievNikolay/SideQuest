package com.example.sidequest.data.places

import com.example.sidequest.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The JSON that a public map or encyclopedia answers with. Every failure is a [PlaceLookupException]. */
internal suspend fun readHttps(
    address: String,
    parameters: List<Pair<String, String>>,
    readTimeoutMillis: Int,
): String = try {
    withContext(Dispatchers.IO) {
        val query = parameters.joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
        }
        val connection = URL("$address?$query").openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = minOf(5_000, readTimeoutMillis)
            connection.readTimeout = readTimeoutMillis
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "SideQuest/${BuildConfig.VERSION_NAME} (https://github.com/TodosievNikolay/SideQuest)")
            if (connection.responseCode != HttpsURLConnection.HTTP_OK ||
                connection.contentLengthLong > MAX_RESPONSE_BYTES
            ) {
                throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
            }
            val coroutineContext = currentCoroutineContext()
            connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (output.size() + count > MAX_RESPONSE_BYTES) {
                        throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                    }
                    output.write(buffer, 0, count)
                }
                coroutineContext.ensureActive()
                output.toString(Charsets.UTF_8.name())
            }
        } finally {
            connection.disconnect()
        }
    }
} catch (error: CancellationException) {
    throw error
} catch (error: IOException) {
    currentCoroutineContext().ensureActive()
    throw PlaceLookupException(PlaceLookupError.NETWORK, error)
}

private const val MAX_RESPONSE_BYTES = 1_048_576
