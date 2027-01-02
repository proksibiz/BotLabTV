package com.nuvio.tv.core.streams.smart

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.os.Build
import android.view.Display
import com.nuvio.tv.data.local.AudioLanguageOption
import com.nuvio.tv.data.local.PlayerSettings
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only the decoder list is static. Re-read HDMI output, network and profile on each search. */
internal object SmartStreamDevice {
    private val hardwareDecoders by lazy { runCatching { decoderHeights() }.getOrNull() }

    @Suppress("DEPRECATION")
    suspend fun snapshot(
        context: Context,
        settings: PlayerSettings,
        runtimeMinutes: Int? = null,
        episode: Boolean = false,
        originalLanguage: String? = null
    ): SmartStreamProfile = withContext(Dispatchers.Default) {
        val display = runCatching {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        // Use the current output mode, not the often-1080p Android UI canvas on 4K boxes.
        val height = runCatching { display?.mode?.physicalHeight }.getOrNull()
        val hdr = runCatching { display?.hdrCapabilities?.supportedHdrTypes }.getOrNull()
        val memory = runCatching {
            val manager = context.getSystemService(ActivityManager::class.java)
            val info = ActivityManager.MemoryInfo()
            manager?.getMemoryInfo(info)
            (info.totalMem / (1024 * 1024)).toInt().takeIf { it > 0 }
        }.getOrNull()
        val speed = runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            manager?.getNetworkCapabilities(manager.activeNetwork)?.linkDownstreamBandwidthKbps
        }.getOrNull()
        val decoders = hardwareDecoders
        SmartStreamProfile(
            displayHeight = height?.takeIf { it > 0 } ?: 1080,
            ramMb = memory,
            decoderHeights = decoders,
            hdr10 = hdr?.contains(Display.HdrCapabilities.HDR_TYPE_HDR10),
            dolbyVision = if (decoders != null && "dv" !in decoders) false
                else hdr?.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION),
            hlg = hdr?.contains(Display.HdrCapabilities.HDR_TYPE_HLG),
            downstreamKbps = speed,
            runtimeMinutes = runtimeMinutes?.takeIf { it > 0 } ?: if (episode) 45 else 100,
            languageTags = audioTags(settings.preferredAudioLanguage, originalLanguage)
        )
    }

    private fun audioTags(preference: String, originalLanguage: String?): Set<String> {
        val language = when (preference) {
            AudioLanguageOption.DEVICE -> Locale.getDefault().language
            AudioLanguageOption.ORIGINAL -> originalLanguage ?: return emptySet()
            AudioLanguageOption.DEFAULT -> return emptySet()
            else -> preference
        }
        val locale = Locale.forLanguageTag(language.replace('_', '-'))
        return listOfNotNull(
            locale.language, runCatching { locale.getISO3Language() }.getOrNull(), locale.getDisplayLanguage(Locale.ENGLISH)
        ).map { it.lowercase() }.filter { it.isNotBlank() }.toSet()
    }

    private fun decoderHeights(): Map<String, Int>? {
        val types = mapOf("video/avc" to "avc", "video/hevc" to "hevc", "video/av01" to "av1",
            "video/x-vnd.on2.vp9" to "vp9", "video/dolby-vision" to "dv")
        val sizes = listOf(7680 to 4320, 3840 to 2160, 2560 to 1440, 1920 to 1080, 1280 to 720)
        val limits = mutableMapOf<String, Int>()
        for (codec in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
            if (codec.isEncoder) continue
            if (Build.VERSION.SDK_INT >= 29) {
                if (!codec.isHardwareAccelerated) continue
            } else if (codec.name.lowercase().startsWith("omx.google.") ||
                codec.name.lowercase().startsWith("c2.android.") || codec.name.lowercase().startsWith("omx.ffmpeg.")) continue
            for (type in codec.supportedTypes) {
                val key = types[type.lowercase()] ?: continue
                val height = runCatching {
                    val video = codec.getCapabilitiesForType(type).videoCapabilities
                    sizes.firstOrNull { (width, height) -> video?.isSizeSupported(width, height) == true }?.second
                }.getOrNull() ?: continue
                limits[key] = maxOf(limits[key] ?: 0, height)
            }
        }
        return limits.takeIf { it.isNotEmpty() }
    }
}
