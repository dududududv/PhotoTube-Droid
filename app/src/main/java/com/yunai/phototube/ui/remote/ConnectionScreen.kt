package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.data.ConnectionStage
import com.yunai.phototube.data.PhotoWallViewModel
import com.yunai.phototube.data.ServerError
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.icons.PhotoLibrary
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import java.io.IOException

/** Findroid-inspired centered server setup & login screen — crisp brand lockup, zero filler copy. */
@Composable
internal fun ConnectionScreen(vm: PhotoWallViewModel, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    var address by rememberSaveable(vm.address) { mutableStateOf(vm.address) }
    var username by rememberSaveable(vm.address) { mutableStateOf("admin") }
    var password by remember(vm.address, vm.stage) { mutableStateOf("") }
    var passwordVisible by remember(vm.stage) { mutableStateOf(false) }

    val doConnect = { if (!vm.busy && address.isNotBlank()) vm.connect(address.trim()) }
    val doLogin = {
        if (!vm.busy && username.isNotBlank() && password.isNotEmpty()) {
            val supplied = password
            password = ""
            vm.login(username.trim(), supplied)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(colors.accent, colors.accentSoft)))
                        .border(0.6.dp, Color.White.copy(alpha = if (dark) 0.30f else 0.45f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(23.dp), tint = colors.onAccent)
                }
                Text(
                    "PhotoTube",
                    color = colors.text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            when (vm.stage) {
                ConnectionStage.ADDRESS, ConnectionStage.CONNECTING -> {
                    GlassTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = "服务器地址",
                        placeholder = "https://photos.example.com",
                        enabled = !vm.busy,
                        leadingIcon = { Icon(Icons.Outlined.Settings, null, Modifier.size(19.dp)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onGo = { doConnect() }),
                        modifier = Modifier.testTag("server-address"),
                    )
                    if (vm.busy) GlassInlineProgress()
                    Spacer(Modifier.height(2.dp))
                    GlassPrimaryButton(
                        text = if (vm.busy) "连接中…" else "连接服务器",
                        onClick = doConnect,
                        enabled = !vm.busy && address.isNotBlank(),
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth().testTag("server-connect"),
                    )
                }
                ConnectionStage.LOGIN -> {
                    Text(vm.address, color = colors.tertiary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    GlassTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "账号",
                        enabled = !vm.busy,
                        leadingIcon = { Icon(Icons.Outlined.Person, null, Modifier.size(19.dp)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                        modifier = Modifier.testTag("local-login-username"),
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "密码",
                        enabled = !vm.busy,
                        leadingIcon = { Icon(Icons.Outlined.Lock, null, Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (password.isNotEmpty()) {
                                TextButton({ passwordVisible = !passwordVisible }) {
                                    Text(if (passwordVisible) "隐藏" else "显示", color = colors.secondary, fontSize = 12.5.sp)
                                }
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onDone = { doLogin() }),
                        modifier = Modifier.testTag("local-login-password"),
                    )
                    if (vm.busy) GlassInlineProgress()
                    Spacer(Modifier.height(2.dp))
                    GlassPrimaryButton(
                        text = if (vm.busy) "登录中…" else "登录",
                        onClick = doLogin,
                        enabled = !vm.busy && username.isNotBlank() && password.isNotEmpty(),
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth().testTag("local-login-submit"),
                    )
                    GlassSecondaryButton(
                        text = "更换服务器",
                        onClick = vm::configure,
                        enabled = !vm.busy,
                        height = 46.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ConnectionStage.INITIALIZE -> {
                    Text(vm.address, color = colors.tertiary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("请先在服务端完成账号初始化", color = colors.secondary, fontSize = 14.5.sp)
                    Spacer(Modifier.height(4.dp))
                    GlassPrimaryButton("重新连接", { vm.connect(vm.address) }, Modifier.fillMaxWidth(), enabled = !vm.busy, height = 50.dp)
                    GlassSecondaryButton("更换服务器", vm::configure, Modifier.fillMaxWidth(), enabled = !vm.busy, height = 46.dp)
                }
                else -> Unit
            }

            vm.error?.let { err ->
                GlassErrorBanner(
                    message = when (err) {
                        is ServerError -> err.message
                        is IOException -> "无法连接服务器，请检查地址与网络"
                        else -> err.message ?: "连接失败"
                    },
                    logId = (err as? ServerError)?.logId,
                    modifier = Modifier.padding(top = 4.dp).testTag("server-error"),
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
