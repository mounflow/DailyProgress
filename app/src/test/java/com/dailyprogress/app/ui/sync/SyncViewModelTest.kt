package com.dailyprogress.app.ui.sync

import com.dailyprogress.app.domain.repository.SyncPeer
import com.dailyprogress.app.domain.sync.SyncOutcome
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.domain.sync.SyncSummary
import com.dailyprogress.app.domain.usecase.sync.SyncUseCases
import com.dailyprogress.app.testutil.MainDispatcherRule
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class SyncViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class FakePeer : SyncPeer {
        var addresses = listOf("192.168.1.5")
        var hostOutcome: suspend (String, (Int) -> Unit) -> SyncOutcome = { _, on -> on(18765); SyncOutcome.Done(SyncSummary(2, 1, 1)) }
        var joinOutcome: SyncOutcome = SyncOutcome.Done(SyncSummary(2, 1, 1))
        var hostCalls = 0
        var joinCalls = 0
        var lastJoin: Triple<String, Int, String>? = null
        override fun localAddresses() = addresses
        override fun newCode() = "K7M2P9QX"
        override suspend fun host(code: String, onListening: (Int) -> Unit): SyncOutcome {
            hostCalls++
            return hostOutcome(code, onListening)
        }
        override suspend fun join(host: String, port: Int, code: String): SyncOutcome {
            joinCalls++
            lastJoin = Triple(host, port, code)
            return joinOutcome
        }
    }

    private val peer = FakePeer()
    private fun vm() = SyncViewModel(SyncUseCases(peer))
    private fun SyncViewModel.outcome() = uiState.value.phase to uiState.value.problem

    @Test fun `host shows code and address, then the result`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.startHost()
        assertEquals(SyncRole.HOST, vm.uiState.value.role)
        assertEquals("K7M2P9QX", vm.uiState.value.code)
        assertEquals(listOf("192.168.1.5"), vm.uiState.value.hosts)
        advanceUntilIdle()
        assertEquals(SyncPhase.DONE, vm.uiState.value.phase)
        assertEquals(SyncSummary(2, 1, 1), vm.uiState.value.summary)
        assertEquals(18765, vm.uiState.value.port)
        assertEquals(1, peer.hostCalls)
    }

    @Test fun `host without wifi is empty but still waits`() = runTest(main.dispatcher) {
        peer.addresses = emptyList()
        val vm = vm()
        vm.startHost()
        assertTrue(vm.uiState.value.hosts.isEmpty())
        advanceUntilIdle()
        assertEquals(SyncPhase.DONE, vm.uiState.value.phase)
    }

    @Test fun `join asks for confirmation, then parses address and uppercases the code`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.chooseJoin()
        vm.onAddressChange(" 192.168.1.8:43210 ")
        vm.onCodeInputChange("k7m2p9qx")
        vm.startJoin()
        assertTrue(vm.uiState.value.confirmJoin)
        assertEquals(0, peer.joinCalls)                     // 还没确认，不能连
        vm.confirmJoin()
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.confirmJoin)
        assertEquals(Triple("192.168.1.8", 43210, "K7M2P9QX"), peer.lastJoin)
        assertEquals(SyncPhase.DONE, vm.uiState.value.phase)
        assertEquals(SyncSummary(2, 1, 1), vm.uiState.value.summary)
    }

    @Test fun `cancelling the confirmation does nothing`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.chooseJoin()
        vm.onAddressChange("192.168.1.8:43210")
        vm.onCodeInputChange("K7M2P9QX")
        vm.startJoin()
        assertTrue(vm.uiState.value.confirmJoin)
        vm.cancelJoin()
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.confirmJoin)
        assertEquals(SyncPhase.IDLE, vm.uiState.value.phase)
        assertEquals(0, peer.joinCalls)
    }

    @Test fun `bad address and bad result are reported without calling the peer`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.chooseJoin()
        vm.onAddressChange("192.168.1.8")
        vm.onCodeInputChange("K7M2P9QX")
        vm.startJoin()
        vm.confirmJoin()
        advanceUntilIdle()
        assertEquals(SyncPhase.FAILED, vm.uiState.value.phase)
        assertEquals(SyncProblem.BAD_ADDRESS, vm.uiState.value.problem)
        assertEquals(0, peer.joinCalls)

        peer.joinOutcome = SyncOutcome.Failed(SyncProblem.UNREACHABLE)
        vm.onAddressChange("192.168.1.8:43210")
        vm.startJoin()
        vm.confirmJoin()
        advanceUntilIdle()
        assertEquals(SyncPhase.FAILED, vm.uiState.value.phase)
        assertEquals(SyncProblem.UNREACHABLE, vm.uiState.value.problem)
        assertNull(vm.uiState.value.summary)
        assertEquals(1, peer.joinCalls)
    }

    @Test fun `missing address or code is reported before asking`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.chooseJoin()
        vm.startJoin()
        assertEquals(SyncProblem.BAD_ADDRESS, vm.uiState.value.problem)
        assertEquals(false, vm.uiState.value.confirmJoin)
        vm.onAddressChange("192.168.1.8:43210")
        vm.startJoin()
        assertEquals(SyncProblem.BAD_CODE, vm.uiState.value.problem)
        assertEquals(false, vm.uiState.value.confirmJoin)
    }

    @Test fun `reset cancels a waiting host and clears state`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.startHost()
        vm.reset()
        assertEquals(SyncUiState(), vm.uiState.value)
    }

    private fun assertTrue(condition: Boolean) = org.junit.Assert.assertTrue(condition)
}
