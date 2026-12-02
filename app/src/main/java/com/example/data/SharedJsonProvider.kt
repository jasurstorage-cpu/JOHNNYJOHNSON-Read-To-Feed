package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.serialization.json.Json

/**
 * Shared singleton serializers to avoid allocating duplicate Moshi reflection
 * and Kotlinx Serialization caches across Room, Retrofit, and AI validators.
 */
object SharedJsonProvider {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = false
        }
    }
}
