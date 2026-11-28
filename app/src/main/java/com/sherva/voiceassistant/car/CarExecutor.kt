package com.sherva.voiceassistant.car

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import com.sherva.voiceassistant.AppLog

/**
 * 车机指令执行器
 *
 * 所有能力均在本机实测验证过：
 *   ✅ 酷我点播  am start -a cn.kuwo.kwmusicauto.action.SEARCH_MUSIC（必须 startActivity，广播无效）
 *   ✅ 媒体键    dispatchMediaKeyEvent
 *   ✅ 导航      androidauto://navi（高德车机版只认这个 scheme，不认 androidamap://）
 *   ✅ 音量      AudioManager
 */
object CarExecutor {

    private const val TAG = "CarExecutor"

    const val KUWO = "cn.kuwo.kwmusiccar"
    const val AMAP_AUTO = "com.autonavi.amapauto"
    const val AMAP_PHONE = "com.autonavi.minimap"
    const val BAIDU = "com.baidu.BaiduMap"
    const val TENCENT = "com.tencent.map"

    private val MUSIC_APPS = listOf(
        KUWO,
        "com.tencent.qqmusiccar",
        "com.kugou.android.auto",
        "com.netease.cloudmusic",
        "com.luna.music.car"
    )

    /**
     * 执行指令。
     * @return 要播报的文本；null 表示不需要播报
     */
    fun execute(ctx: Context, cmd: CarCommand): String? {
        AppLog.i(TAG, "exec: $cmd")
        return when (cmd) {
            // ---------- 导航 ----------
            is CarCommand.NaviTo -> naviTo(ctx, cmd.dest)
            is CarCommand.NaviToLatLng -> naviLatLng(ctx, cmd.dest, cmd.lat, cmd.lon)
            CarCommand.NaviCancel -> {
                openApp(ctx, AMAP_AUTO)
                "已退出导航"
            }
            CarCommand.NaviHome -> "请先在导航里设置家庭地址"
            CarCommand.NaviCompany -> "请先在导航里设置公司地址"
            CarCommand.NaviEta -> "请看导航屏幕"

            // ---------- 音乐 ----------
            is CarCommand.MusicPlay -> play(ctx, cmd.song, cmd.singer)
            CarCommand.MusicPause -> { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE); "已暂停" }
            CarCommand.MusicResume -> { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY); "继续播放" }
            CarCommand.MusicNext -> { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT); null }
            CarCommand.MusicPrev -> { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS); null }
            CarCommand.MusicStop -> { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_STOP); "已停止" }

            // ---------- 音量 ----------
            CarCommand.VolumeUp -> { volume(ctx, +1); null }
            CarCommand.VolumeDown -> { volume(ctx, -1); null }
            CarCommand.VolumeMax -> { volumeMax(ctx); "音量已调到最大" }
            CarCommand.VolumeMin -> { volumeMin(ctx); "音量已调到最小" }
            CarCommand.VolumeMute -> { volumeMute(ctx); "已静音" }

            // ---------- 其他 ----------
            is CarCommand.OpenApp -> openByName(ctx, cmd.name)
        }
    }

    // ================= 导航 =================

    /**
     * 导航到地名。
     * 高德车机版只响应 androidauto:// 这个 scheme（实测 androidamap:// 无法 resolve）。
     */
    private fun naviTo(ctx: Context, dest: String): String {
        if (dest.isBlank()) return "请说目的地"

        if (installed(ctx, AMAP_AUTO)) {
            val uri = "androidauto://navi?sourceApplication=voiceassistant" +
                    "&poiname=${Uri.encode(dest)}&dev=0"
            if (startUri(ctx, AMAP_AUTO, uri)) return "正在导航到$dest"
        }
        if (installed(ctx, AMAP_PHONE)) {
            val uri = "androidamap://viewMap?sourceApplication=voiceassistant" +
                    "&poiname=${Uri.encode(dest)}&dev=0"
            if (startUri(ctx, AMAP_PHONE, uri)) return "正在打开地图，搜索$dest"
        }
        if (installed(ctx, BAIDU)) {
            val uri = "baidumap://map/geocoder?address=${Uri.encode(dest)}&src=android.voiceassistant"
            if (startUri(ctx, BAIDU, uri)) return "正在打开百度地图"
        }
        if (installed(ctx, TENCENT)) {
            val uri = "qqmap://map/search?keyword=${Uri.encode(dest)}&referer=voiceassistant"
            if (startUri(ctx, TENCENT, uri)) return "正在打开腾讯地图"
        }
        return "没有找到导航应用"
    }

    private fun naviLatLng(ctx: Context, dest: String, lat: Double, lon: Double): String {
        if (installed(ctx, AMAP_AUTO)) {
            val uri = "androidauto://navi?sourceApplication=voiceassistant" +
                    "&poiname=${Uri.encode(dest)}&lat=$lat&lon=$lon&dev=0"
            if (startUri(ctx, AMAP_AUTO, uri)) return "正在导航到$dest"
        }
        if (installed(ctx, AMAP_PHONE)) {
            val uri = "androidamap://navi?sourceApplication=voiceassistant" +
                    "&poiname=${Uri.encode(dest)}&lat=$lat&lon=$lon&dev=0&style=2"
            if (startUri(ctx, AMAP_PHONE, uri)) return "正在导航到$dest"
        }
        return "没有找到导航应用"
    }

    // ================= 音乐 =================

    /**
     * 点播。酷我必须用 startActivity，用 sendBroadcast 会静默失败（实测 result=0 不切歌）。
     */
    private fun play(ctx: Context, song: String, singer: String): String? {
        if (song.isBlank() && singer.isBlank()) {
            mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
            return null
        }

        if (installed(ctx, KUWO)) {
            val ok = runCatching {
                ctx.startActivity(Intent("cn.kuwo.kwmusicauto.action.SEARCH_MUSIC").apply {
                    setPackage(KUWO)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra("name", song)
                    putExtra("singer", singer)
                    putExtra("album", "")
                    putExtra("cn.kuwo.kwmusicauto.version", 3)
                })
                true
            }.getOrElse { false }
            if (ok) {
                return if (singer.isNotBlank()) "正在播放${singer}的${song}" else "正在播放$song"
            }
        }

        // 兜底：拉起任一音乐 App 后按播放
        for (pkg in MUSIC_APPS) {
            if (installed(ctx, pkg) && openApp(ctx, pkg)) {
                mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
                return "已打开音乐，但无法精确点播"
            }
        }
        return "没有找到可用的音乐应用"
    }

    private fun mediaKey(ctx: Context, code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }.onFailure { AppLog.w(TAG, "mediaKey failed: ${it.message}") }
    }

    // ================= 音量 =================

    private fun volume(ctx: Context, dir: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (dir > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
    }

    private fun volumeMax(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.setStreamVolume(AudioManager.STREAM_MUSIC,
            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
    }

    private fun volumeMin(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
    }

    private fun volumeMute(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
    }

    // ================= 其他 =================

    private fun openByName(ctx: Context, name: String): String {
        val pkg = when {
            name.contains("音乐") || name.contains("酷我") -> KUWO
            name.contains("导航") || name.contains("高德") -> AMAP_AUTO
            name.contains("百度") -> BAIDU
            name.contains("腾讯") -> TENCENT
            else -> null
        }
        return if (pkg != null && installed(ctx, pkg) && openApp(ctx, pkg)) {
            "已打开$name"
        } else {
            "没有找到$name"
        }
    }

    // ================= 工具 =================

    private fun installed(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    private fun openApp(ctx: Context, pkg: String): Boolean = runCatching {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    }.getOrDefault(false)

    private fun startUri(ctx: Context, pkg: String, uri: String): Boolean = runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrElse {
        AppLog.w(TAG, "startUri failed: $uri (${it.message})")
        false
    }
}
