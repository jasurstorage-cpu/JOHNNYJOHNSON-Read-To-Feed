package com.example.data.remote.client

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

internal fun OkHttpClient.Builder.addDebugHttpLogging(): OkHttpClient.Builder = apply {
    addInterceptor(
        HttpLoggingInterceptor().apply {
            redactHeader("x-goog-api-key")
            redactHeader("Authorization")
            level = HttpLoggingInterceptor.Level.BASIC
        }
    )
}
