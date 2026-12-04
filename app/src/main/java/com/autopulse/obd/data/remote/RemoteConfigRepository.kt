package com.autopulse.obd.data.remote

import android.content.Context
import com.autopulse.obd.ai.RemoteConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteConfigRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
) {
    suspend fun load(url: String?): RemoteConfig {
        val local = loadLocal()
        val remoteUrl = url?.trim().orEmpty()
        if (remoteUrl.isBlank()) return local
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(remoteUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use local
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use local
                    json.decodeFromString(RemoteConfig.serializer(), body)
                }
            }.getOrElse { local }
        }
    }

    fun loadLocal(): RemoteConfig = runCatching {
        context.assets.open("remote_config.default.json").bufferedReader().use { it.readText() }
            .let { json.decodeFromString(RemoteConfig.serializer(), it) }
    }.getOrElse { RemoteConfig() }
}
