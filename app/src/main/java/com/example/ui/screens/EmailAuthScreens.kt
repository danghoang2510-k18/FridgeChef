package com.example.ui.screens

import android.util.Patterns
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import com.example.ui.components.*
import com.example.ui.theme.BepColors
import com.google.firebase.Firebase
import com.google.firebase.auth.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal fun accountError(error: Exception): String = when (error) {
    is FirebaseAuthWeakPasswordException -> "Mật khẩu chưa đạt yêu cầu bảo mật. Hãy dùng ít nhất 8 ký tự."
    is FirebaseAuthUserCollisionException -> "Email này đã có tài khoản. Hãy đăng nhập hoặc dùng Quên mật khẩu. Nếu đã dùng Google, hãy đăng nhập Google và liên kết mật khẩu trong mục Tài khoản."
    is FirebaseAuthInvalidCredentialsException -> "Email hoặc mật khẩu không hợp lệ."
    is com.google.firebase.FirebaseTooManyRequestsException -> "Bạn đã thử quá nhiều lần. Vui lòng chờ rồi thử lại."
    is com.google.firebase.FirebaseNetworkException -> "Không kết nối được mạng. Vui lòng thử lại."
    else -> when ((error as? FirebaseAuthException)?.errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" -> "Đăng nhập email chưa được bật trên Firebase."
        "ERROR_REQUIRES_RECENT_LOGIN" -> "Hãy đăng xuất rồi đăng nhập lại trước khi liên kết mật khẩu."
        else -> "Không thực hiện được thao tác. Vui lòng thử lại."
    }
}

internal fun validRegistration(name: String, email: String, password: String, confirm: String): String? = when {
    name.trim().isEmpty() -> "Hãy nhập tên hiển thị."
    !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Hãy nhập email hợp lệ."
    password.length < 8 -> "Mật khẩu cần ít nhất 8 ký tự."
    password != confirm -> "Mật khẩu xác nhận chưa khớp."
    else -> null
}

@Composable
internal fun PasswordField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, label = { Text(label) }, enabled = enabled, singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { TextButton({ visible = !visible }) { Text(if (visible) "Ẩn" else "Hiện") } },
        modifier = Modifier.fillMaxWidth())
}

@Composable
fun EmailLoginScreen(onBack: () -> Unit) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Passwords intentionally live only in memory, never in saved instance state.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = (LocalContext.current.findActivity() as androidx.activity.ComponentActivity).lifecycleScope
    val context = LocalContext.current
    androidx.activity.compose.BackHandler(enabled = busy) { }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        BepTopBar(if (register) "Tạo tài khoản" else "Đăng nhập bằng email", { if (!busy) onBack() })
        Column(Modifier.padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (register) "Căn bếp của riêng bạn" else "Chào mừng bạn trở lại", style = MaterialTheme.typography.headlineSmall)
            if (register) OutlinedTextField(name, { name = it.take(60) }, label = { Text("Tên hiển thị") }, enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(email, { email = it.take(254) }, label = { Text("Email") }, enabled = !busy, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            PasswordField(password, { password = it }, "Mật khẩu", !busy)
            if (register) PasswordField(confirm, { confirm = it }, "Nhập lại mật khẩu", !busy)
            error?.let { Text(it, color = BepColors.Error) }
            message?.let { Text(it, color = BepColors.Primary) }
            PrimaryButton(if (register) "Đăng ký" else "Đăng nhập", loading = busy, enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                error = if (register) validRegistration(name, email, password, confirm)
                    else if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() || password.isEmpty()) "Hãy nhập email và mật khẩu." else null
                if (error == null) {
                    busy = true
                    scope.launch {
                        try {
                            if (register) {
                                val user = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await().user!!
                                user.updateProfile(userProfileChangeRequest { displayName = name.trim() }).await()
                                user.sendEmailVerification().await()
                            } else {
                                Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
                                // Links Facebook if the user came here from a "same email" collision.
                                com.example.util.AuthHelper.linkPendingCredentialIfAny(context)
                            }
                        } catch (e: CancellationException) { throw e
                        } catch (e: Exception) { error = accountError(e)
                        } finally { busy = false; password = ""; confirm = "" }
                    }
                }
            })
            if (!register) TextButton(enabled = !busy, onClick = {
                if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) { error = "Nhập email trước khi yêu cầu đặt lại mật khẩu." }
                else {
                    busy = true; error = null
                    scope.launch {
                        try {
                            Firebase.auth.sendPasswordResetEmail(email.trim()).await()
                            message = "Nếu email có tài khoản phù hợp, bạn sẽ nhận được hướng dẫn đặt lại mật khẩu. Hãy kiểm tra cả thư rác."
                        } catch (e: CancellationException) { throw e
                        } catch (e: Exception) { error = accountError(e)
                        } finally { busy = false }
                    }
                }
            }) { Text("Quên mật khẩu?") }
            TextButton(enabled = !busy, onClick = { register = !register; error = null; message = null; password = ""; confirm = "" }) {
                Text(if (register) "Đã có tài khoản? Đăng nhập" else "Chưa có tài khoản? Đăng ký")
            }
        }
    }
}

@Composable
fun VerifyEmailScreen(onVerified: () -> Unit, onSignOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Mở liên kết xác thực trong email để tiếp tục. Nếu chưa nhận được, bạn có thể gửi lại.") }
    var lastSent by rememberSaveable { mutableLongStateOf(0L) }
    Column(Modifier.fillMaxSize().padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Xác thực email", style = MaterialTheme.typography.headlineSmall)
        Text(Firebase.auth.currentUser?.email.orEmpty())
        Text(message)
        PrimaryButton("Tôi đã xác thực", loading = busy, enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    Firebase.auth.currentUser?.reload()?.await()
                    val user = Firebase.auth.currentUser
                    if (user?.isEmailVerified == true) { user.getIdToken(true).await(); onVerified() }
                    else message = "Email chưa được xác thực. Hãy mở liên kết trong email rồi thử lại."
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) { message = accountError(e)
                } finally { busy = false }
            }
        })
        SecondaryButton("Gửi lại email xác thực", enabled = !busy, onClick = {
            if (System.currentTimeMillis() - lastSent < 60_000) message = "Vui lòng chờ 60 giây giữa các lần gửi."
            else {
                busy = true
                scope.launch {
                    try { Firebase.auth.currentUser?.sendEmailVerification()?.await(); lastSent = System.currentTimeMillis(); message = "Đã gửi email xác thực. Hãy kiểm tra hộp thư và thư rác." }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { message = accountError(e) }
                    finally { busy = false }
                }
            }
        })
        TextButton(onClick = onSignOut, enabled = !busy) { Text("Đăng xuất / Dùng email khác") }
    }
}

@Composable
internal fun AccountSecurityDialog(onDismiss: () -> Unit) {
    val user = Firebase.auth.currentUser
    val hasPassword = user?.providerData?.any { it.providerId == "password" } == true
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("Tài khoản") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(user?.email ?: "Tài khoản chưa có email")
            if (!hasPassword) {
                PasswordField(password, { password = it }, "Mật khẩu mới", !busy)
                PasswordField(confirm, { confirm = it }, "Nhập lại mật khẩu", !busy)
            }
            message?.let { Text(it) }
        }
    }, confirmButton = {
        TextButton(enabled = !busy && user?.email != null, onClick = {
            if (!hasPassword && (password.length < 8 || password != confirm)) message = "Mật khẩu cần ít nhất 8 ký tự và xác nhận phải khớp."
            else {
                busy = true
                scope.launch {
                    try {
                        if (hasPassword) Firebase.auth.sendPasswordResetEmail(user!!.email!!).await()
                        else user!!.linkWithCredential(EmailAuthProvider.getCredential(user.email!!, password)).await()
                        password = ""; confirm = ""
                        message = if (hasPassword) "Đã gửi hướng dẫn đặt lại mật khẩu qua email." else "Đã liên kết. Bạn có thể đăng nhập bằng Google hoặc email/mật khẩu."
                    } catch (e: CancellationException) { throw e
                    } catch (e: Exception) { message = accountError(e)
                    } finally { busy = false }
                }
            }
        }) { Text(if (hasPassword) "Gửi email đặt lại" else "Liên kết mật khẩu") }
    }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Đóng") } })
}
