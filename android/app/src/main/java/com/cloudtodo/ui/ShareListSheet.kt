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

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text("共享清单 · ${list.icon} ${list.name}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                Text("无需邮箱，分享 6 位邀请码或扫码即可双向同步", fontSize = 12.sp, color = Color(0xFF64748B))
            }

            if (shareEnabled && !shareCode.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFF8FAFC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Text("6 位共享邀请码", fontSize = 12.sp, color = Color(0xFF64748B))
                            Text(
                                text = shareCode!!,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                color = Color(0xFF3B5BDB)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(shareCode!!))
                                        onToast("已复制共享码 $shareCode")
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("复制", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val link = "${serverUrl.trimEnd('/')}/?join=$shareCode"
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "加入我的 CloudToDo 共享清单「${list.name}」\n6 位邀请码：$shareCode\n链接：$link")
                                        }
                                        context.startActivity(Intent.createChooser(send, "分享清单"))
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("分享", fontSize = 12.sp)
                                }
                            }
                        }

                        qrBitmap?.let { bmp ->
                            Spacer(Modifier.size(10.dp))
                            Surface(shape = RoundedCornerShape(12.dp), color = Color.White, shadowElevation = 2.dp) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "共享二维码",
                                    modifier = Modifier
                                        .size(104.dp)
                                        .padding(6.dp)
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
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("重置邀请码", fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { confirmClose = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("关闭共享", fontSize = 13.sp, color = Color(0xFFDC2626))
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("当前清单未开启共享", color = Color(0xFF64748B), fontSize = 14.sp)
                        if (isOwner) {
                            Button(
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
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B5BDB)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("开启共享并生成 6 位码")
                            }
                        }
                    }
                }
            }

            // Members List
            Text("成员列表 (${members.size})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF475569))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                members.forEach { m ->
                    Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3B5BDB)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(m.username.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Spacer(Modifier.size(10.dp))
                            Text(m.username, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (m.role == "owner") {
                                Surface(color = Color(0xFFE0E7FF), shape = RoundedCornerShape(6.dp)) {
                                    Text("房主", color = Color(0xFF3730A3), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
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
                                }) {
                                    Text("移除", color = Color(0xFFDC2626), fontSize = 13.sp)
                                }
                            } else {
                                Text("成员", fontSize = 12.sp, color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }

            if (!isOwner) {
                TextButton(onClick = { confirmLeave = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("退出此共享清单", color = Color(0xFFDC2626), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("关闭共享？") },
            text = { Text("关闭共享后，其他成员将立即失去该清单的访问权限。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        confirmClose = false
                        scope.launch {
                            runCatching { CloudToDoApi.disableShare(serverUrl, token, list.id) }
                                .onSuccess {
                                    shareEnabled = false
                                    shareCode = null
                                    members = members.filter { it.role == "owner" }
                                    onUpdated()
                                    onToast("已关闭共享并移除其他成员")
                                }
                                .onFailure { onToast(it.message ?: "关闭失败") }
                        }
                    }
                ) { Text("确认关闭") }
            },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("取消") } }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("退出共享清单？") },
            text = { Text("确定退出「${list.name}」吗？") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        confirmLeave = false
                        scope.launch {
                            runCatching { CloudToDoApi.removeMember(serverUrl, token, list.id, currentUserId) }
                                .onSuccess {
                                    onUpdated()
                                    onLeftList()
                                    onDismiss()
                                    onToast("已退出「${list.name}」")
                                }
                                .onFailure { onToast(it.message ?: "退出失败") }
                        }
                    }
                ) { Text("退出") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("取消") } }
        )
    }
}
