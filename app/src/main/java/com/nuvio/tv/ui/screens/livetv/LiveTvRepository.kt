package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal class LiveTvRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val stores: ProfileDataStoreFactory
) {
    private val documents = context.contentResolver
    private val playlist = stringPreferencesKey("playlist")
    private val guide = stringPreferencesKey("guide")
    private val document = booleanPreferencesKey("document")

    // Do not use the app's debug URL logger, breadcrumb interceptor or shared disk cache.
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private fun store(owner: LiveOwner) = stores.get(owner.profile, "live_tv_${owner.account}")

    suspend fun read(owner: LiveOwner): LiveSource? {
        val prefs = store(owner).data.first()
        return LiveSource(prefs[playlist] ?: return null, prefs[guide].orEmpty(), prefs[document] == true)
    }

    suspend fun save(owner: LiveOwner, source: LiveSource?, valid: () -> Boolean) {
        if (source?.document == true) {
            documents.takePersistableUriPermission(Uri.parse(source.playlist), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        store(owner).edit { prefs ->
            if (!valid()) return@edit
            if (source == null) {
                prefs.clear()
            } else {
                prefs[playlist] = source.playlist
                prefs[guide] = source.guide
                prefs[document] = source.document
            }
        }
    }

    suspend fun channels(source: LiveSource): LivePlaylist {
        require(source.valid())
        if (!source.document) return stream(source.playlist) { input, finalUrl -> parsePlaylist(input, finalUrl) }
        return runInterruptible(Dispatchers.IO) {
            val input = documents.openInputStream(Uri.parse(source.playlist)) ?: throw IOException()
            input.use { parsePlaylist(it, null) }
        }
    }

    suspend fun schedule(url: String, channels: List<LiveChannel>): LiveGuide =
        stream(url) { input, _ -> parseGuide(input, channels, System.currentTimeMillis()) }

    private suspend fun <T> stream(url: String, parse: (InputStream, String) -> T): T =
        suspendCancellableCoroutine { pending ->
            val call = client.newCall(Request.Builder().url(url).build())
            pending.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = pending.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use {
                            if (!it.isSuccessful) throw IOException()
                            val body = it.body ?: throw IOException()
                            val input = object : FilterInputStream(body.byteStream()) {
                                override fun read(b: ByteArray, off: Int, len: Int): Int {
                                    if (!pending.isActive) throw IOException()
                                    return super.read(b, off, len)
                                }
                            }
                            parse(input, it.request.url.toString())
                        }
                    } catch (e: Exception) {
                        pending.resumeWithException(e)
                        return
                    }
                    pending.resume(result)
                }
            })
        }
}
