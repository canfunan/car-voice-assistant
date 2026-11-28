package com.sherva.voiceassistant.car

/**
 * 车机指令 —— ASR 文本 → 结构化命令
 *
 * 只处理「导航」和「音乐」两大类，其余交回 LLM 闲聊。
 * 全部离线规则匹配，不依赖云端 NLU。
 */
sealed class CarCommand {

    // ---------------- 导航 ----------------
    /** 导航到某地（只有地名，无坐标） */
    data class NaviTo(val dest: String) : CarCommand()
    /** 导航到坐标 */
    data class NaviToLatLng(val dest: String, val lat: Double, val lon: Double) : CarCommand()
    object NaviCancel : CarCommand()
    object NaviHome : CarCommand()
    object NaviCompany : CarCommand()
    object NaviEta : CarCommand()

    // ---------------- 音乐 ----------------
    /** 播放指定歌曲/歌手 */
    data class MusicPlay(val song: String, val singer: String = "") : CarCommand()
    object MusicPause : CarCommand()
    object MusicResume : CarCommand()
    object MusicNext : CarCommand()
    object MusicPrev : CarCommand()
    object MusicStop : CarCommand()

    // ---------------- 音量 ----------------
    object VolumeUp : CarCommand()
    object VolumeDown : CarCommand()
    object VolumeMax : CarCommand()
    object VolumeMin : CarCommand()
    object VolumeMute : CarCommand()

    // ---------------- 其他 ----------------
    data class OpenApp(val name: String) : CarCommand()

    companion object {
        /** 解析失败返回 null，交回 LLM */
        fun parse(raw: String): CarCommand? = CarCommandParser.parse(raw)
    }
}
