package com.example.data

import com.squareup.moshi.Moshi
import kotlinx.serialization.json.Json

/**
 * Shared singleton serializers to avoid allocating duplicate Moshi
 * and Kotlinx Serialization caches across Room, Retrofit, and AI validators.
 */
object SharedJsonProvider {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .build()
    }

    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = false
        }
    }
}
