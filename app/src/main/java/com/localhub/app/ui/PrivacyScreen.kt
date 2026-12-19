package com.localhub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.localhub.app.core.PrivacyManager
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository

@Composable
fun PrivacyScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    val version by Repository.version.collectAsState()
    var hasPin by remember { mutableStateOf(PrivacyManager.hasPin()) }
    var unlocked by remember { mutableStateOf(PrivacyManager.isUnlocked()) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(version, unlocked, hasPin) {
        entries = if (hasPin && unlocked) {
            runCatching { Repository.privateEntries() }.getOrDefault(emptyList())
        } else emptyList()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "隐私空间",
            onBack = onBack,
            actions = {
                if (hasPin && unlocked) TextButton(onClick = {
                    PrivacyManager.lock()
                    unlocked = false
                }) { Text("锁定") }
            },
        )
        when {
            !hasPin -> SetupPin(onDone = {
                hasPin = true
                unlocked = true
            })
            !unlocked -> UnlockPin(onUnlocked = { unlocked = true })
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp)) {
                item {
                    Text(
                        "这里只做 PIN 隐藏与应用私有目录隔离，不是文件加密；忘记 PIN 无法找回。",
                        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                    )
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("搜索隐私内容") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                val filtered = entries.filter { e ->
                    query.isBlank() || listOf(e.title, e.description, e.remark, e.tags, e.categoryPath, e.content)
                        .any { it.contains(query, ignoreCase = true) }
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyState(
                            if (entries.isEmpty()) "隐私空间是空的" else "没有匹配内容",
                            if (entries.isEmpty()) "在任意条目详情点“移入隐私”" else "换个关键词试试",
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { entry ->
                        EntryRow(entry, onClick = { onOpenEntry(entry.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupPin(onDone: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("设置隐私 PIN", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "用 4–12 位数字保护隐私入口。PIN 只保存在本机，没有联网找回。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(16.dp))
                PinField("PIN", pin) { pin = it.take(12).filter(Char::isDigit) }
                Spacer(Modifier.height(10.dp))
                PinField("再次输入", confirm) { confirm = it.take(12).filter(Char::isDigit) }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        error = when {
                            pin.length !in 4..12 -> "PIN 需要 4–12 位数字"
                            pin != confirm -> "两次输入不一致"
                            else -> null
                        }
                        if (error == null) {
                            PrivacyManager.setPin(pin).fold(
                                onSuccess = { onDone() },
                                onFailure = { error = it.message ?: "设置失败" },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("创建隐私空间") }
            }
        }
    }
}

@Composable
private fun UnlockPin(onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("输入 PIN", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text("解锁后才会显示隐私条目。", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(16.dp))
                PinField("PIN", pin) { pin = it.take(12).filter(Char::isDigit) }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (PrivacyManager.verify(pin)) onUnlocked() else error = "PIN 不正确"
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("解锁") }
            }
        }
    }
}

@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}
