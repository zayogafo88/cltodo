package com.cloudtodo.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.ListMemberDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareListSheet(
    list: ListEntity,
    serverUrl: String,
    token: String,
    currentUserId: String,
    onDismiss: () -> Unit,
    onUpdated: () -> Unit,
    onLeftList: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var shareEnabled by remember(list.id) { mutableStateOf(list.shareEnabled) }
    var shareCode by remember(list.id) { mutableStateOf(list.shareCode) }
    var members by remember(list.id) { mutableStateOf<List<ListMemberDto>>(emptyList()) }
    var confirmClose by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val isOwner = list.myRole == "owner"

    LaunchedEffect(list.id) {
        runCatching { CloudToDoApi.fetchMembers(serverUrl, token, list.id) }
            .onSuccess { members = it }
            .onFailure { onToast(it.message ?: "加载成员失败") }
    }

    val qrBitmap = remember(shareEnabled, shareCode, serverUrl) {
        if (shareEnabled && !shareCode.isNullOrBlank()) {
            val link = "${serverUrl.trimEnd('/')}/?join=$shareCode"
            generateQrBitmap(link, 440)
        } else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("共享列表", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)

            if (shareEnabled && !shareCode.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Text("6 位共享邀请码", fontSize = 12.sp, color = AppColors.TextSecondary)
                            Text(
                                text = shareCode!!,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                color = AppColors.AccentBlue
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(shareCode!!))
                                        onToast("已复制共享码 $shareCode")
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, tint = AppColors.TextPrimary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("复制", fontSize = 12.sp, color = AppColors.TextPrimary)
                                }
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0096E6)),
                                    shape = RoundedCornerShape(8.dp),
                                    onClick = {
                                        val link = "${serverUrl.trimEnd('/')}/?join=$shareCode"
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "加入我的 CloudToDo 共享列表「${list.name}」\n6 位邀请码：$shareCode\n链接：$link")
                                        }
                                        context.startActivity(Intent.createChooser(send, "邀请方式..."))
                                    }
                                ) {
                                    Icon(Icons.Outlined.Share, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("邀请", fontSize = 12.sp)
                                }
                            }
                        }

                        qrBitmap?.let { bmp ->
                            Spacer(Modifier.size(10.dp))
                            Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "共享二维码",
                                    modifier = Modifier.size(100.dp).padding(6.dp)
                                )
                            }
                        }
                    }
                }

                if (isOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { CloudToDoApi.enableOrResetShare(serverUrl, token, list.id) }
                                        .onSuccess {
                                            shareEnabled = it.shareEnabled
                                            shareCode = it.shareCode
                                            onUpdated()
                                            onToast("已重置共享码为 ${it.shareCode}")
                                        }
                                        .onFailure { onToast(it.message ?: "重置失败") }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, null, tint = AppColors.TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("重置邀请码", fontSize = 13.sp, color = AppColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { confirmClose = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("关闭共享", fontSize = 13.sp, color = AppColors.Danger)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "请邀请一些人员。在其加入后，将在此处显示。",
                        color = AppColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    if (isOwner) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentBlue, contentColor = AppColors.OnAccent),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    runCatching { CloudToDoApi.enableOrResetShare(serverUrl, token, list.id) }
                                        .onSuccess {
                                            shareEnabled = it.shareEnabled
                                            shareCode = it.shareCode
                                            onUpdated()
                                            onToast("已生成共享码：${it.shareCode}")
                                        }
                                        .onFailure { onToast(it.message ?: "开启失败") }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("邀请方式...（生成 6 位码）", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        "拥有此链接和账号的任何人都可以加入和编辑此列表。",
                        color = AppColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            if (members.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.forEach { m ->
                        Surface(color = AppColors.Surface, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(28.dp).clip(CircleShape).background(AppColors.AccentBlue.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(m.username.take(1).uppercase(), color = AppColors.AccentBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Spacer(Modifier.size(10.dp))
                                Text(m.username, fontSize = 14.sp, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                                if (m.role == "owner") {
                                    Text("房主", color = AppColors.AccentBlue, fontSize = 12.sp)
                                } else if (isOwner) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            runCatching { CloudToDoApi.removeMember(serverUrl, token, list.id, m.id) }
                                                .onSuccess {
                                                    members = members.filterNot { it.id == m.id }
                                                    onUpdated()
                                                    onToast("已移除成员 ${m.username}")
                                                }
                                                .onFailure { onToast(it.message ?: "移除失败") }
                                        }
                                    }) { Text("移除", color = AppColors.Danger, fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }

            if (!isOwner) {
                TextButton(onClick = { confirmLeave = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("退出此共享列表", color = AppColors.Danger)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            containerColor = AppColors.Dialog,
            title = { Text("关闭共享？", color = AppColors.TextPrimary) },
            text = { Text("关闭共享后，其他成员将立即失去访问权限。", color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClose = false
                    scope.launch {
                        runCatching { CloudToDoApi.disableShare(serverUrl, token, list.id) }
                            .onSuccess {
                                shareEnabled = false
                                shareCode = null
                                members = members.filter { it.role == "owner" }
                                onUpdated()
                                onToast("已关闭共享")
                            }
                    }
                }) { Text("确认关闭", color = AppColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("取消", color = AppColors.TextSecondary) } }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = AppColors.Dialog,
            title = { Text("退出共享列表？", color = AppColors.TextPrimary) },
            text = { Text("确定退出「${list.name}」吗？", color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch {
                        runCatching { CloudToDoApi.removeMember(serverUrl, token, list.id, currentUserId) }
                            .onSuccess { onUpdated(); onLeftList(); onDismiss(); onToast("已退出「${list.name}」") }
                    }
                }) { Text("退出", color = AppColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("取消", color = AppColors.TextSecondary) } }
        )
    }
}
