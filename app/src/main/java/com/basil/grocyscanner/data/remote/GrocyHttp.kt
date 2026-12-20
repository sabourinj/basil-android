package com.basil.grocyscanner.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.request.takeFrom
import io.ktor.client.utils.EmptyContent
import io.ktor.client.statement.discardRemaining
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.takeFrom
import java.io.IOException

/**
 * The one HTTP client every Grocy call goes through, so connections to Grocy are reused.
 * Nothing is logged, so the API key never ends up in a log.
 */
object GrocyHttp {

    const val API_KEY_HEADER = "GROCY-API-KEY"
    private const val MAX_REDIRECTS = 3
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

    val shared: HttpClient by lazy {
        HttpClient(OkHttp) {
            grocyDefaults()
            // Redirects are Basil's to follow, below
            engine { config { followRedirects(false); followSslRedirects(false) } }
        }.followGrocyRedirects()
    }

    fun HttpClientConfig<*>.grocyDefaults() {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
    }

    /**
     * Follows Grocy's redirects (such as http:// to https:// behind a reverse proxy) keeping
     * the method and body: a plain client turns a POST or PUT into a body-less GET. Only on
     * the same host and never from HTTPS down to HTTP, so the API key stays where it was sent.
     */
    fun HttpClient.followGrocyRedirects(): HttpClient = apply {
        plugin(HttpSend).intercept { request ->
            var current = request
            var call = execute(current)
            var followed = 0
            while (call.response.status.value in REDIRECT_CODES) {
                val location = call.response.headers[HttpHeaders.Location] ?: return@intercept call
                val from = current.url.build()
                // Resolved as a browser would: the query is the Location's own, not added to the old one
                val target = runCatching {
                    URLBuilder(from).apply { parameters.clear() }.takeFrom(location).build()
                }.getOrNull() ?: return@intercept call
                runCatching { call.response.discardRemaining() }

                if (from.protocol == URLProtocol.HTTPS && target.protocol != URLProtocol.HTTPS) {
                    throw GrocyRedirectException(
                        "The server redirected from HTTPS to insecure HTTP (${target.host}). Update your server URL.",
                    )
                }
                if (!from.host.equals(target.host, ignoreCase = true)) {
                    throw GrocyRedirectException(
                        "The server redirected the API request to ${target.host}. Check your server URL or proxy authentication.",
                    )
                }
                if (followed >= MAX_REDIRECTS) {
                    throw GrocyRedirectException("Too many redirects from the server. Check your server base URL.")
                }
                followed++

                val method = if (call.response.status.value == 303 && current.method != HttpMethod.Head) {
                    HttpMethod.Get
                } else {
                    current.method
                }
                val previous = current
                current = HttpRequestBuilder().apply {
                    takeFrom(previous)
                    url.parameters.clear()
                    url.takeFrom(target)
                    this.method = method
                    if (method == HttpMethod.Get || method == HttpMethod.Head) setBody(EmptyContent)
                }
                call = execute(current)
            }
            call
        }
    }
}

/** A redirect Basil won't follow. The server did answer, so this isn't being offline. */
class GrocyRedirectException(message: String) : IOException(message)
