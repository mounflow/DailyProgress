package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.sync.SyncOutcome

/** 手机间同步的通道（同一 Wi-Fi 下直接连）。实现见 data/sync/LanSync */
interface SyncPeer {
    /** 本机可被同一 Wi-Fi 下另一台手机连上的 IPv4 地址；没有 Wi-Fi 时是空的 */
    fun localAddresses(): List<String>

    /** 新的配对码（大写字母和数字） */
    fun newCode(): String

    /**
     * 作为接收方：在随机端口等另一台手机连过来。对方配对成功后，把对方的数据和本机合并、写回本机，
     * 再把合并后的数据交给对方，两边就一样了。端口开好后调用 [onListening]。
     */
    suspend fun host(code: String, onListening: (port: Int) -> Unit): SyncOutcome

    /** 作为发起方：连到 [host]:[port]，把本机数据交给对方，拿到合并结果后替换本机数据 */
    suspend fun join(host: String, port: Int, code: String): SyncOutcome
}
