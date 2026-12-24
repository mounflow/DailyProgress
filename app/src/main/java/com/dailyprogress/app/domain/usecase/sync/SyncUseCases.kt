package com.dailyprogress.app.domain.usecase.sync

import com.dailyprogress.app.domain.repository.SyncPeer
import com.dailyprogress.app.domain.sync.SyncOutcome
import com.dailyprogress.app.domain.sync.SyncProblem

/** 手机间同步（同一 Wi-Fi 下两台手机直接合并数据）。界面上的一行地址拆成主机和端口 */
class SyncUseCases(private val peer: SyncPeer) {
    fun localAddresses(): List<String> = peer.localAddresses()
    fun newCode(): String = peer.newCode()

    suspend fun host(code: String, onListening: (Int) -> Unit): SyncOutcome = peer.host(code, onListening)

    /** [address] 可以写 192.168.1.5:18765，或者只写主机（端口不能省） */
    suspend fun join(address: String, code: String): SyncOutcome {
        val text = address.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        val colon = text.lastIndexOf(':')
        if (colon <= 0 || colon == text.lastIndex) return SyncOutcome.Failed(SyncProblem.BAD_ADDRESS)
        val host = text.substring(0, colon).trim().removeSurrounding("[", "]")
        val port = text.substring(colon + 1).trim().toIntOrNull() ?: return SyncOutcome.Failed(SyncProblem.BAD_ADDRESS)
        if (host.isEmpty() || port !in 1..65535) return SyncOutcome.Failed(SyncProblem.BAD_ADDRESS)
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isEmpty()) return SyncOutcome.Failed(SyncProblem.BAD_CODE)
        return peer.join(host, port, cleanCode)
    }
}
