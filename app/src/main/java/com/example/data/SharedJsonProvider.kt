package com.example.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * Shared singleton serializer to avoid allocating duplicate Kotlinx Serialization
 * caches across Room, Retrofit, BackupManager, and AI validators.
 */
object SharedJsonProvider {
    @OptIn(ExperimentalSerializationApi::class)
    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = false
            encodeDefaults = true
            explicitNulls = false
        }
    }
}
