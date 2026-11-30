package com.hopeone.ollibudget

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private enum class SyncAction { CONNECT, BACKUP, LIST }
private val syncDate = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
private val driveScopes = listOf(
    Scope("https://www.googleapis.com/auth/drive.appdata"),
    Scope("openid"),
    Scope("https://www.googleapis.com/auth/userinfo.email")
)

// 사용자가 요청한 작업에만 Drive 권한을 사용한다. 계정 주소만 로컬에 기억하고 토큰은 저장하지 않는다.
@Composable
internal fun DriveSyncScreen(model: BudgetViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("drive_sync", Context.MODE_PRIVATE) }
    val authorization = remember(context) { Identity.getAuthorizationClient(context) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(prefs.getString("email", null)) }
    val defaultDevice = remember { Build.MODEL.trim().take(25).ifBlank { "Android" } }
    var device by rememberSaveable { mutableStateOf(prefs.getString("device", defaultDevice).orEmpty()) }
    var last by remember { mutableLongStateOf(prefs.getLong("last_sync", 0)) }
    var busy by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<SyncAction?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf<List<DriveBackup>?>(null) }
    var selected by remember { mutableStateOf<DriveBackup?>(null) }
    var restoreToken by remember { mutableStateOf<String?>(null) }

    fun failure(error: Exception) = when (error) {
        is BackupConflict -> "기존 거래 또는 사진과 충돌했습니다. 기존 데이터는 유지했습니다."
        is DriveFailure -> when (error.status) {
            401, 403 -> "Google Drive 접근 권한을 확인해 주세요. 로그아웃 후 다시 연결할 수 있습니다."
            404 -> "선택한 백업을 Google Drive에서 찾지 못했습니다."
            507 -> "Google Drive 저장 공간이 부족합니다."
            else -> "Google Drive 요청에 실패했습니다. (오류 ${error.status})"
        }
        is com.google.android.gms.common.api.ApiException -> "Google 계정 연결에 실패했습니다. Play 서비스 및 OAuth 설정을 확인해 주세요. (오류 ${error.statusCode})"
        is java.io.FileNotFoundException -> "백업 또는 복원에 필요한 파일을 찾지 못했습니다."
        is java.io.IOException -> "네트워크나 파일 저장 중 오류가 발생했습니다. 연결과 남은 저장 공간을 확인해 주세요."
        else -> "백업을 처리하지 못했습니다. 백업 형식과 파일 상태를 확인해 주세요."
    }

    fun updateLastSync() {
        last = System.currentTimeMillis()
        prefs.edit().putLong("last_sync", last).apply()
    }

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message = failure(error) }
            finally { busy = false }
        }
    }

    suspend fun perform(action: SyncAction, result: AuthorizationResult) {
        val token = checkNotNull(result.accessToken)
        val client = DriveBackupClient(token)
        val account = client.accountEmail()
        if (action != SyncAction.CONNECT && email != account) {
            message = "연결된 계정과 선택한 Google 계정이 다릅니다. 계정을 다시 연결해 주세요."
            return
        }
        when (action) {
            SyncAction.CONNECT -> {
                email = account
                prefs.edit().putString("email", account).apply()
            }
            SyncAction.BACKUP -> {
                val file = File.createTempFile("olli-backup-", ".zip", context.cacheDir)
                try {
                    BackupArchive(context).write(file)
                    client.upload(file, device.trim().ifBlank { defaultDevice })
                    updateLastSync()
                    message = "Google Drive에 백업했습니다."
                } finally { file.delete() }
            }
            SyncAction.LIST -> {
                val items = client.list()
                if (items.isEmpty()) message = "복원할 백업이 없습니다."
                else {
                    restoreToken = token
                    backups = items
                }
            }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { response ->
        val action = pending
        pending = null
        if (response.resultCode == Activity.RESULT_OK && action != null) runAction {
            perform(action, authorization.getAuthorizationResultFromIntent(response.data))
        }
    }

    fun start(action: SyncAction) = runAction {
        val builder = AuthorizationRequest.builder().setRequestedScopes(driveScopes)
        email?.let { builder.setAccount(Account(it, "com.google")) }
        val result = authorization.authorize(builder.build()).awaitResult()
        val intent = result.pendingIntent
        if (intent != null) {
            pending = action
            try { consent.launch(IntentSenderRequest.Builder(intent).build()) }
            catch (error: Exception) { pending = null; throw error }
        } else perform(action, result)
    }

    fun logOut() = runAction {
        val account = email
        email = null
        last = 0
        restoreToken = null
        prefs.edit().remove("email").remove("last_sync").apply()
        if (account != null) {
            val result = authorization.authorize(AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes).setAccount(Account(account, "com.google")).build()).awaitResult()
            result.accessToken?.let { authorization.clearToken(ClearTokenRequest.builder().setToken(it).build()).awaitResult() }
        }
    }

    fun goBack() { if (!busy && pending == null) close() }
    BackHandler { goBack() }
    // 차콜·골드 테마를 그대로 사용한다. 버튼 크기와 내부 여백은 이 화면에서 조정한다.
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            BudgetIconButton(R.drawable.ic_budget_back, R.string.entry_back, action = ::goBack)
            Text(stringResource(R.string.drive_sync_title), style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.drive_account))
                Text(email ?: stringResource(R.string.drive_no_account), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(enabled = !busy && pending == null, onClick = {
                if (email == null) start(SyncAction.CONNECT) else logOut()
            }) { Text(stringResource(if (email == null) R.string.drive_login else R.string.drive_logout)) }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(device, {
                    if (it.toByteArray().size <= 80) {
                        device = it
                        prefs.edit().putString("device", it.trim().ifBlank { defaultDevice }).apply()
                    }
                }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    label = { Text(stringResource(R.string.drive_device)) })
                HorizontalDivider()
                Text(stringResource(R.string.drive_last_sync))
                Text(if (last == 0L) stringResource(R.string.drive_never) else syncDate.format(Instant.ofEpochMilli(last)))
            }
        }
        val available = email != null && !busy && pending == null
        Button(onClick = { start(SyncAction.BACKUP) }, modifier = Modifier.fillMaxWidth(), enabled = available) {
            Text(stringResource(R.string.drive_backup_now))
        }
        OutlinedButton(onClick = { start(SyncAction.LIST) }, modifier = Modifier.fillMaxWidth(), enabled = available) {
            Text(stringResource(R.string.drive_restore))
        }
        Text(stringResource(R.string.drive_backup_note), style = MaterialTheme.typography.bodySmall)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }

    backups?.let { items ->
        AlertDialog(
            onDismissRequest = { backups = null; restoreToken = null },
            title = { Text(stringResource(R.string.drive_pick_backup)) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    items.forEach { item ->
                        TextButton(onClick = { backups = null; selected = item }) {
                            Text("${item.deviceName} (${syncDate.format(Instant.parse(item.createdAt))})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { backups = null; restoreToken = null }) { Text(stringResource(R.string.entry_cancel)) } }
        )
    }
    selected?.let { item ->
        AlertDialog(
            onDismissRequest = { selected = null; restoreToken = null },
            title = { Text(stringResource(R.string.drive_confirm_restore)) },
            text = { Text(stringResource(R.string.drive_restore_note)) },
            confirmButton = {
                TextButton(onClick = {
                    val token = restoreToken
                    selected = null
                    restoreToken = null
                    if (token != null) runAction {
                        val file = File.createTempFile("olli-restore-", ".zip", context.cacheDir)
                        try {
                            DriveBackupClient(token).download(item.id, file)
                            model.setDarkTheme(BackupArchive(context).restore(file))
                            updateLastSync()
                            message = "백업 데이터를 복원했습니다."
                        } finally { file.delete() }
                    }
                }) { Text(stringResource(R.string.drive_restore)) }
            },
            dismissButton = { TextButton(onClick = { selected = null; restoreToken = null }) { Text(stringResource(R.string.entry_cancel)) } }
        )
    }
    message?.let { value ->
        AlertDialog(onDismissRequest = { message = null }, text = { Text(value) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("확인") } })
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
