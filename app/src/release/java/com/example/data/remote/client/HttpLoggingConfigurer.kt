package com.example.data.remote.client

import okhttp3.OkHttpClient

internal fun OkHttpClient.Builder.addDebugHttpLogging(): OkHttpClient.Builder = this
