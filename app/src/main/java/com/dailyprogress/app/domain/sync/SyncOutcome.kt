package com.dailyprogress.app.domain.sync

/** 一次手机间同步的结果 */
sealed interface SyncOutcome {
    data class Done(val summary: SyncSummary) : SyncOutcome
    data class Failed(val problem: SyncProblem) : SyncOutcome
}

/** 同步完两台手机上都有的数据量 */
data class SyncSummary(val plans: Int, val entries: Int, val conversations: Int)

/** 同步没成的原因（界面上换成给人看的话） */
enum class SyncProblem {
    BAD_ADDRESS,   // 地址没填对
    UNREACHABLE,   // 连不上对方（不在同一个 Wi-Fi、地址不对、对方没在等）
    BAD_CODE,      // 配对码不对
    BAD_DATA,      // 对方发来的数据读不了
    NO_PERMISSION, // Android 17 上没有「附近的设备」权限（不能连同一 Wi-Fi 下的设备）
    FAILED,        // 其他出错
}
