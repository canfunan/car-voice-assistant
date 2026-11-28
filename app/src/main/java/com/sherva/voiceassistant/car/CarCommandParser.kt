package com.sherva.voiceassistant.car

/**
 * 车机指令规则解析器 —— 纯离线、零依赖
 *
 * 解析顺序很重要：先导航，再音乐。避免「去听歌」被当成导航目的地。
 */
object CarCommandParser {

    private val PAUSE = setOf("暂停", "停一下", "别放了", "先停", "暂停播放", "暂停音乐")
    private val RESUME = setOf("继续", "继续播放", "接着放", "恢复播放")
    private val NEXT = setOf("下一首", "下一曲", "下一个", "切歌", "换一首", "换一首歌")
    private val PREV = setOf("上一首", "上一曲", "上一个", "前一首")
    private val STOP = setOf("停止播放", "关掉音乐", "关闭音乐", "退出音乐")

    private val CANCEL_NAVI = setOf("取消导航", "退出导航", "关闭导航", "结束导航")
    private val HOME = setOf("回家", "导航回家", "我要回家")
    private val COMPANY = setOf("去公司", "导航去公司", "回公司")
    private val ETA = setOf("还有多久", "还有多远", "多久到", "几点到", "剩余时间")

    /** 导航前缀，按长度降序 */
    private val NAVI_PREFIX = listOf(
        "导航到", "导航去", "导航至", "带我去", "我要去", "我想去", "开车去", "怎么去", "去"
    )

    /** 播放前缀 */
    private val PLAY_PREFIX = listOf(
        "播放", "放一首", "来一首", "来首", "我想听", "我要听", "听一下", "放一下", "给我放", "唱一首"
    )

    fun parse(raw: String): CarCommand? {
        if (raw.isBlank()) return null
        val t = raw.trim()
            .replace("。", "").replace("，", "").replace("！", "")
            .replace("？", "").replace(",", "").replace(".", "")
            .replace(" ", "")
        if (t.isEmpty()) return null

        // ---- 精确词表 ----
        if (t in PAUSE) return CarCommand.MusicPause
        if (t in RESUME) return CarCommand.MusicResume
        if (t in NEXT) return CarCommand.MusicNext
        if (t in PREV) return CarCommand.MusicPrev
        if (t in STOP) return CarCommand.MusicStop
        if (t in CANCEL_NAVI) return CarCommand.NaviCancel
        if (t in HOME) return CarCommand.NaviHome
        if (t in COMPANY) return CarCommand.NaviCompany
        if (t in ETA) return CarCommand.NaviEta

        // ---- 音量 ----
        parseVolume(t)?.let { return it }

        // ---- 导航（优先于播放）----
        for (p in NAVI_PREFIX) {
            if (t.startsWith(p) && t.length > p.length) {
                val dest = t.substring(p.length).trim()
                if (dest.isNotEmpty() && !dest.startsWith("听") && !dest.startsWith("放")) {
                    return CarCommand.NaviTo(dest)
                }
            }
        }

        // ---- 播放 ----
        for (p in PLAY_PREFIX) {
            if (t.startsWith(p) && t.length > p.length) {
                var q = t.substring(p.length).trim()
                q = q.removeSuffix("的歌").removeSuffix("的歌曲").removeSuffix("的音乐")
                if (q.isNotEmpty()) return splitSong(q)
            }
        }
        if (t.endsWith("的歌") && t.length > 2) {
            return CarCommand.MusicPlay(song = "", singer = t.removeSuffix("的歌"))
        }

        // ---- 打开 App ----
        if (t.startsWith("打开") && t.length > 2) {
            return CarCommand.OpenApp(t.substring(2))
        }

        return null
    }

    /** "周杰伦的稻香" → song=稻香, singer=周杰伦 */
    private fun splitSong(q: String): CarCommand.MusicPlay {
        val parts = q.split("的", "唱")
        return if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            CarCommand.MusicPlay(song = parts[1].trim(), singer = parts[0].trim())
        } else {
            CarCommand.MusicPlay(song = q)
        }
    }

    private fun parseVolume(t: String): CarCommand? {
        if (t.contains("静音") || t.contains("关掉声音")) return CarCommand.VolumeMute
        if (t.contains("最大声") || t.contains("音量最大") || t.contains("声音最大")) return CarCommand.VolumeMax
        if (t.contains("最小声") || t.contains("音量最小") || t.contains("声音最小")) return CarCommand.VolumeMin
        if (t.contains("大声") || t.contains("大一点") || t.contains("调大") ||
            t.contains("增大") || t.contains("声音大")) return CarCommand.VolumeUp
        if (t.contains("小声") || t.contains("小一点") || t.contains("调小") ||
            t.contains("减小") || t.contains("声音小")) return CarCommand.VolumeDown
        return null
    }
}
