package com.example.util

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Mở lại [whenSignedIn] mỗi lần tài khoản đăng nhập (giá trị chuyển sang true).
 *
 * ViewModel sống qua đăng xuất, còn listener Firestore thì bị từ chối và dừng hẳn lúc đăng xuất.
 * Không mở lại thì đăng nhập lại nhanh sẽ kẹt ở trạng thái lỗi cũ.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> Flow<Boolean>.switchOnSignIn(whenSignedOut: Flow<T>, whenSignedIn: () -> Flow<T>): Flow<T> =
    distinctUntilChanged().flatMapLatest { signedIn -> if (signedIn) whenSignedIn() else whenSignedOut }
