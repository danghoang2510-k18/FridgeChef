package com.example.util

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowTest {

    /** Listener giả: trả dữ liệu, rồi bị từ chối khi đăng xuất giống Firestore. */
    private fun reloginAfter(gapMs: Long) = runTest {
        val signedIn = MutableStateFlow(true)
        var data = "cũ"
        val listener = flow {
            emit(data)
            signedIn.first { !it }
            throw IllegalStateException("PERMISSION_DENIED")
        }.catch { emit("lỗi") }
        val state = signedIn.switchOnSignIn(flowOf("đang tải")) { listener }
            .stateIn(backgroundScope, SharingStarted.WhileSubscribed(5000), "đang tải")

        var screen = launch { state.collect {} }
        delay(1000)
        assertEquals("cũ", state.value)

        signedIn.value = false
        delay(50)
        screen.cancel()
        data = "mới"
        delay(gapMs)
        signedIn.value = true
        screen = launch { state.collect {} }
        delay(1000)
        assertEquals("mới", state.value)
        screen.cancel()
    }

    @Test fun quickReloginReloadsData() = reloginAfter(300)
    @Test fun reloginJustBeforeSharingTimeoutReloadsData() = reloginAfter(4500)
    @Test fun slowReloginReloadsData() = reloginAfter(8000)
}
