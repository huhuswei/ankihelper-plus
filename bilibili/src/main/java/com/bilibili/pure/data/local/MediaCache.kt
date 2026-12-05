package com.bilibili.pure.data.local

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.bilibili.pure.BilibiliApp
import java.io.File

/**
 * 媒体缓存统一管理，两类缓存各自不超过 [AppSettings.cacheLimitMb]：
 * - 播放缓存：ExoPlayer 的 [SimpleCache]，边看边存，重复观看/来回拖动不再重新拉流；
 * - 识别音频缓存：ASR 下载的纯音频（见 AudioPcmPipeline）。
 *
 * 都放在 filesDir 下（不用 cacheDir），避免被系统按缓存清理掉。
 */
object MediaCache {

    private const val PLAYBACK_DIR = "playback_cache"

    /** 识别音频缓存目录名（AudioPcmPipeline 使用）。 */
    const val AUDIO_DIR = "subtitle_gen"

    private var playbackCache: SimpleCache? = null
    private var playbackLimitMb = -1

    /** 正在使用播放缓存的播放器数量：>0 时不能重建/释放缓存（release 要求无人访问）。 */
    private var playbackUsers = 0

    /** 有播放器在用时的待清理标记，等播放器释放后再真正删。 */
    private var pendingClear = false

    fun audioDir(context: Context): File = File(context.filesDir, AUDIO_DIR)

    fun playbackDir(context: Context): File = File(context.filesDir, PLAYBACK_DIR)

    /**
     * 取播放缓存实例。上限变化时重建；若有播放器正在使用则沿用旧实例（下次取用时再重建）。
     */
    @Synchronized
    fun playbackCache(context: Context): SimpleCache {
        val app = context.applicationContext
        val limit = AppSettings.cacheLimitMb
        val current = playbackCache
        if (current != null && (limit == playbackLimitMb || playbackUsers > 0)) return current
        current?.release()
        playbackCache = null
        val evictor: CacheEvictor = LeastRecentlyUsedCacheEvictor(limit.toLong() * 1024 * 1024)
        val created = SimpleCache(playbackDir(app), evictor, StandaloneDatabaseProvider(app))
        playbackCache = created
        playbackLimitMb = limit
        return created
    }

    @Synchronized
    fun acquirePlayback(context: Context): SimpleCache {
        playbackUsers++
        return playbackCache(context)
    }

    @Synchronized
    fun releasePlayback() {
        playbackUsers = (playbackUsers - 1).coerceAtLeast(0)
        if (playbackUsers == 0 && pendingClear) {
            pendingClear = false
            playbackCache?.release()
            playbackCache = null
            playbackLimitMb = -1
            playbackDir(BilibiliApp.instance).deleteRecursively()
        }
    }

    /** 两类缓存的总占用字节数。 */
    fun totalSizeBytes(context: Context): Long =
        dirSize(audioDir(context)) + dirSize(playbackDir(context))

    /**
     * 清空两类缓存，返回释放的字节数。
     * 播放缓存有播放器在用时不强行释放（会破坏正在读的缓存），改为等播放器退出后再删。
     */
    @Synchronized
    fun clearAll(context: Context): Long {
        val app = context.applicationContext
        val freed = totalSizeBytes(app)
        audioDir(app).deleteRecursively()
        if (playbackUsers == 0) {
            playbackCache?.release()
            playbackCache = null
            playbackLimitMb = -1
            playbackDir(app).deleteRecursively()
        } else {
            pendingClear = true
        }
        return freed
    }

    /**
     * 缓存键：只用 scheme+host+path，丢掉整个查询串。
     *
     * B 站播放地址的查询串全是每次取流都会变的签名参数（deadline/e/upsig/…），
     * 带上其中任何一个都会导致缓存永远命不中；而区分资源与清晰度的是路径
     * （如 `.../123456-1-30280.m4s` 里的 30280），所以去掉查询串不会串码。
     */
    fun cacheKey(uri: Uri): String =
        uri.buildUpon().query(null).fragment(null).build().toString()

    private fun dirSize(dir: File): Long {
        val files = dir.listFiles() ?: return 0L
        var sum = 0L
        for (f in files) {
            sum += if (f.isFile) f.length() else dirSize(f)
        }
        return sum
    }
}
