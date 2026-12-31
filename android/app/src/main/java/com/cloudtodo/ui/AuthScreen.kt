package com.cloudtodo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthScreen(
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    onScanQr: () -> Unit,
    onLogin: (username: String, password: String) -> Unit,
    onRegister: (username: String, password: String, inviteCode: String) -> Unit,
    onUseOffline: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    isLoading: Boolean,
    errorMessage: String?
) {
    var isRegister by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AppColors.AccentBlue,
        unfocusedBorderColor = AppColors.Divider,
        focusedTextColor = AppColors.TextPrimary,
        unfocusedTextColor = AppColors.TextPrimary,
        focusedLabelColor = AppColors.AccentBlue,
        unfocusedLabelColor = AppColors.TextSecondary,
        focusedContainerColor = AppColors.Surface,
        unfocusedContainerColor = AppColors.Surface
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .imePadding()
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AppColors.AccentBlue,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(30.dp))
                }
            }
            Text("CloudToDo", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Text("微软 To Do 自建平替 · 多端同步", fontSize = 13.sp, color = AppColors.TextSecondary)

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.ListCanvas, RoundedCornerShape(10.dp))
                    .padding(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (!isRegister) AppColors.Dialog else Color.Transparent,
                    shadowElevation = if (!isRegister && !AppColors.IsDark) 1.dp else 0.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { isRegister = false }
                ) {
                    Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("登录", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (!isRegister) AppColors.AccentBlue else AppColors.TextSecondary)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isRegister) AppColors.Dialog else Color.Transparent,
                    shadowElevation = if (isRegister && !AppColors.IsDark) 1.dp else 0.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { isRegister = true }
                ) {
                    Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("邀请注册", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (isRegister) AppColors.AccentBlue else AppColors.TextSecondary)
                    }
                }
            }

            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text("服务器地址 (Worker URL)") },
                singleLine = true,
                colors = fieldColors,
                trailingIcon = {
                    IconButton(onClick = onScanQr) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "扫码录入地址", tint = AppColors.AccentBlue)
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            TextButton(onClick = onScanQr, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = AppColors.AccentBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("扫码录入服务器地址", fontSize = 13.sp, color = AppColors.AccentBlue)
            }

            if (isRegister) {
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it.uppercase() },
                    label = { Text("注册邀请码") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("用户名") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                colors = fieldColors,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Surface(color = AppColors.ErrorBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(errorMessage, color = AppColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                }
            }

            Button(
                onClick = {
                    if (isRegister) onRegister(username, password, inviteCode)
                    else onLogin(username, password)
                },
                enabled = !isLoading && username.isNotBlank() && password.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentBlue, contentColor = AppColors.OnAccent),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = AppColors.OnAccent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isRegister) "注册并登录" else "登录 CloudToDo", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (onCancel != null || onUseOffline != null) {
                TextButton(
                    onClick = { (onCancel ?: onUseOffline)?.invoke() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (onCancel != null) "返回继续离线使用" else "不登录，先离线使用（数据存本地，随时登录同步）",
                        fontSize = 13.sp,
                        color = AppColors.TextSecondary
                    )
                }
            }
        }
    }
}
