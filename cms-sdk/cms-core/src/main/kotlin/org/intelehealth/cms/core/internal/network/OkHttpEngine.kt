package org.intelehealth.cms.core.internal.network

import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CertificatePinner
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.HttpResponse
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TIMEOUT_SECONDS = 30L

/** Default [HttpEngine]: OkHttp with certificate pins per host. */
internal class OkHttpEngine(
    pins: Map<String, Set<String>>,
) : HttpEngine {
    private val client: OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .certificatePinner(pinner(pins))
            .build()

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResponse =
        execute(
            Request
                .Builder()
                .url(url)
                .headers(headers.toHeaders())
                .post(body.toRequestBody(JSON))
                .build(),
        )

    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse =
        execute(
            Request
                .Builder()
                .url(url)
                .headers(headers.toHeaders())
                .get()
                .build(),
        )

    override suspend fun put(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): HttpResponse {
        val contentType = headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
        return execute(
            Request
                .Builder()
                .url(url)
                .headers(headers.toHeaders())
                .put(body.toRequestBody(contentType?.toMediaTypeOrNull()))
                .build(),
        )
    }

    private suspend fun execute(request: Request): HttpResponse =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val result =
                            try {
                                response.use {
                                    HttpResponse(
                                        status = it.code,
                                        headers = it.headers.associate { (name, value) -> name.lowercase() to value },
                                        body = it.body?.string().orEmpty(),
                                    )
                                }
                            } catch (e: IOException) {
                                continuation.resumeWithException(e)
                                return
                            }
                        continuation.resume(result)
                    }
                },
            )
        }

    private companion object {
        const val TAG = "IntelehealthCms"
        val JSON = "application/json; charset=utf-8".toMediaType()

        /**
         * One bad entry (config validation should already have dropped it) is skipped and logged,
         * so it cannot make every connection fail until an app update.
         */
        @Suppress("SpreadOperator") // runs once per engine, on a handful of pins
        fun pinner(pins: Map<String, Set<String>>): CertificatePinner {
            val builder = CertificatePinner.Builder()
            pins.forEach { (host, hostPins) ->
                try {
                    builder.add(host, *hostPins.toTypedArray())
                } catch (_: IllegalArgumentException) {
                    Log.w(TAG, "Certificate pins for an invalid host were skipped")
                }
            }
            return builder.build()
        }
    }
}
