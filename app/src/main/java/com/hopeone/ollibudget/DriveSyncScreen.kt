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

import androidx.compose.foundation.clickable
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class BackupAction { CONNECT, BACKUP, LIST }
private val backupDate = DateTimeFormatter.ofPattern("yyyy.MM.dd a h:mm", Locale.KOREA).withZone(ZoneId.systemDefault())
private val tradeDate = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREA)
private fun dayText(day: Long?) = day?.let { tradeDate.format(LocalDate.ofEpochDay(it)) } ?: "없음"
private fun BackupInfo.label(): String = buildString {
    appendLine(backupDate.format(created))
    append(device)
    if (model.isNotBlank() && device != model) append(" ($model)")
    appendLine()
    append(if (count < 0) "이전 형식 · 선택 후 상세 확인" else "거래 ${money(count)}건")
    append(" / " + String.format(Locale.KOREA, "%.2fMB", bytes / 1048576.0))
    if (app.isNotBlank()) append("\n소비노트 v$app")
    if (first != null) append("\n${dayText(first)} ~ ${dayText(last)}")
}

internal fun backupFailure(error: Exception) = when (error) {
        is EmptyBackup -> "거래가 없는 백업은 사용할 수 없습니다."
        is ChangedData -> "비교 이후 거래가 변경되었습니다. 백업을 다시 선택해 주세요."
        is SafetyFailure -> "로컬 안전 백업을 만들지 못해 복원을 중단했습니다. 저장 공간과 영수증 파일을 확인해 주세요."
        is java.util.zip.ZipException -> "손상된 백업 파일입니다. 복원할 수 없습니다."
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

private val driveScopes = listOf(
    Scope("https://www.googleapis.com/auth/drive.appdata"),
    Scope("openid"),
    Scope("https://www.googleapis.com/auth/userinfo.email")
)

// 사용자가 요청한 작업에만 Drive 권한을 사용한다. 계정 주소만 로컬에 기억하고 토큰은 저장하지 않는다.
@Composable
internal fun DriveSyncScreen(model: BudgetViewModel, restore: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("drive_sync", Context.MODE_PRIVATE) }
    val authorization = remember(context) { Identity.getAuthorizationClient(context) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(prefs.getString("email", null)) }
    val defaultDevice = remember { Build.MODEL.trim().take(25).ifBlank { "Android" } }
    var device by rememberSaveable { mutableStateOf(prefs.getString("device", defaultDevice).orEmpty()) }
    val archive = remember { BackupArchive(context.applicationContext) }
    val running by model.backupRunning.collectAsState()
    val resultMessage by model.backupMessage.collectAsState()
    val current by model.entries.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<BackupAction?>(null) }
    val busy = loading || running || pending != null
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf<List<DriveBackup>>(emptyList()) }
    var selected by remember { mutableStateOf<Pair<File, BackupInfo>?>(null) }
    var local by remember { mutableStateOf<List<File>>(emptyList()) }
    var restoreToken by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(restore, running) {
        if (restore && !running) local = archive.localFiles()
    }

    fun runAction(block: suspend () -> Unit) {
        if (loading || running) return
        loading = true
        scope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message = backupFailure(error) }
            finally { loading = false }
        }
    }

    suspend fun perform(action: BackupAction, result: AuthorizationResult) {
        val token = checkNotNull(result.accessToken)
        val client = DriveBackupClient(token)
        val account = client.accountEmail()
        if (action != BackupAction.CONNECT && email != account) {
            message = "연결된 계정과 선택한 Google 계정이 다릅니다. 계정을 다시 연결해 주세요."
            return
        }
        when (action) {
            BackupAction.CONNECT -> {
                email = account
                prefs.edit().putString("email", account).apply()
            }
            BackupAction.BACKUP -> model.runBackup {
                val file = File.createTempFile("sobinote-", ".zip", context.cacheDir)
                try {
                    val info = archive.write(file)
                    client.upload(file, info)
                    "Google Drive에 거래 ${money(info.count)}건을 백업했습니다."
                } finally { file.delete() }
            }
            BackupAction.LIST -> {
                backups = client.list().sortedByDescending { it.info.created }
                restoreToken = token
                if (backups.isEmpty()) message = "Google Drive에 복원할 백업이 없습니다."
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

    fun start(action: BackupAction) = runAction {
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
        backups = emptyList()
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
            Text(stringResource(if (restore) R.string.drive_restore else R.string.drive_backup_now), style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.drive_account))
                Text(email ?: stringResource(R.string.drive_no_account), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(enabled = !busy && pending == null, onClick = {
                if (email == null) start(BackupAction.CONNECT) else logOut()
            }) { Text(stringResource(if (email == null) R.string.drive_login else R.string.drive_logout)) }
        }
        val available = email != null && !busy
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(if (running && restore) "안전 백업 생성 및 복원 중…" else if (running) "백업 생성 및 전송 중…" else "확인 중…")
        }
        if (!restore) {
            OutlinedTextField(device, {
                if (it.toByteArray().size <= 80) {
                    device = it
                    prefs.edit().putString("device", it.trim().ifBlank { defaultDevice }).apply()
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                label = { Text(stringResource(R.string.drive_device)) })
            Text("거래와 영수증, 분류, 거래처, 테마를 새 파일로 저장합니다. 기존 백업은 유지됩니다.")
            Button({ start(BackupAction.BACKUP) }, Modifier.fillMaxWidth(), enabled = available) { Text("백업 만들기") }
        } else {
            Button({ start(BackupAction.LIST) }, Modifier.fillMaxWidth(), enabled = available) { Text("Google Drive 백업 목록 보기") }
            backups.forEach { item ->
                HorizontalDivider()
                Text(item.info.label(), Modifier.fillMaxWidth().clickable(enabled = !busy) {
                    runAction {
                        val file = File.createTempFile("restore-", ".zip", context.cacheDir)
                        try {
                            DriveBackupClient(checkNotNull(restoreToken)).download(item, file)
                            selected = file to archive.inspect(file, item.info)
                        } finally { if (selected?.first != file) file.delete() }
                    }
                }.padding(vertical = 8.dp))
            }
            HorizontalDivider()
            Text("이 기기의 안전 백업", color = MaterialTheme.colorScheme.primary)
            if (local.isEmpty()) Text("복원 직전에 만든 안전 백업이 여기에 표시됩니다.")
            local.forEach { file ->
                Text(backupDate.format(Instant.ofEpochMilli(file.lastModified())) + " · " +
                    android.text.format.Formatter.formatFileSize(context, file.length()),
                    Modifier.fillMaxWidth().clickable(enabled = !busy) {
                        runAction { selected = file to archive.inspect(file) }
                    }.padding(vertical = 12.dp))
            }
        }
    }

    selected?.let { (file, info) ->
        val rows = current
        val last = rows.maxOfOrNull { it.day }
        val outdated = info.count < rows.size || (last != null && (info.last ?: Long.MIN_VALUE) < last) ||
            rows.any { (it.savedAt ?: 0L) > info.created.toEpochMilli() }
        val temporary = file.parentFile == context.cacheDir
        fun cancel() {
            if (temporary) file.delete()
            selected = null
        }
        DisposableEffect(file) {
            onDispose { if (temporary && !model.backupRunning.value) file.delete() }
        }
        AlertDialog(
            onDismissRequest = ::cancel,
            title = { Text("복원 전 비교") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("현재 기기 · 거래 ${money(rows.size)}건\n마지막 거래일 ${dayText(last)}")
                    HorizontalDivider()
                    Text(info.label())
                    Text("백업 마지막 거래일 ${dayText(info.last)}")
                    if (outdated) Text("주의! 현재보다 거래가 적거나 오래된 백업입니다.",
                        color = MaterialTheme.colorScheme.error, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text(stringResource(R.string.drive_restore_note))
                }
            },
            confirmButton = {
                TextButton({
                    model.runBackup {
                        try {
                            model.setDarkTheme(archive.restore(file, rows))
                            "거래 ${money(info.count)}건을 복원하고 금액을 확인했습니다."
                        } finally { if (temporary) file.delete() }
                    }
                    selected = null
                }, enabled = !busy) { Text("복원하기") }
            },
            dismissButton = { TextButton(::cancel) { Text("취소") } }
        )
    }
    (message ?: resultMessage)?.let { value ->
        fun dismiss() { message = null; model.clearBackupMessage() }
        AlertDialog(onDismissRequest = ::dismiss, text = { Text(value) },
            confirmButton = { TextButton(::dismiss) { Text("확인") } })
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
