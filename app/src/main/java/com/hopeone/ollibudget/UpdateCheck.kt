package com.hopeone.ollibudget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// 공개 배포 저장소가 따로 개설되면 소유자/저장소 이름만 변경한다. 인증 정보를 보내지 않는다.
private const val REPOSITORY = "hopeone/sobinote"

internal fun installedVersion(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

// 소수점 이하가 아니라 각 자릿수를 독립적으로 비교한다. 없는 끝자리는 0이다.
internal fun newerRelease(current: String, remote: String): Boolean {
    fun parts(value: String): List<Int> {
        require(value.matches(Regex("""[vV]?[0-9]+(\.[0-9]+)+""")))
        return value.trimStart('v', 'V').split('.').map { it.toInt() }
    }
    val local = parts(current)
    val latest = parts(remote)
    for (i in 0 until maxOf(local.size, latest.size)) {
        val a = local.getOrElse(i) { 0 }
        val b = latest.getOrElse(i) { 0 }
        if (a != b) return b > a
    }
    return false
}

internal fun updateFailure(status: Int, limited: Boolean = false) = when {
    limited || status == 429 -> "GitHub API 호출 한도에 도달했습니다. 잠시 후 다시 시도해 주세요."
    status == 404 -> "등록된 정식 릴리즈가 없습니다."
    status == 401 || status == 403 -> "저장소에 접근할 수 없습니다. 공개 배포 설정을 확인해 주세요."
    status == 0 -> "저장소가 비공개이거나 찾을 수 없어 업데이트를 확인할 수 없습니다."
    else -> "GitHub API 요청에 실패했습니다. (오류 $status)"
}

private data class Update(val message: String, val page: String? = null)

private suspend fun checkRelease(current: String): Update = withContext(Dispatchers.IO) {
    fun request(path: String) = (URL("https://api.github.com/repos/$REPOSITORY$path")
        .openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 15000
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "Sobinote")
    }
    try {
        val connection = request("/releases/latest")
        val release = try {
            val status = connection.responseCode
            if (status == 404) {
                // GitHub는 비공개 저장소와 릴리즈 미등록 모두에 404를 반환한다.
                val repo = request("")
                try {
                    val code = repo.responseCode
                    return@withContext Update(updateFailure(when (code) {
                        200 -> 404
                        404 -> 0
                        else -> code
                    }, repo.getHeaderField("X-RateLimit-Remaining") == "0" && code == 403))
                } finally { repo.disconnect() }
            }
            if (status != 200) return@withContext Update(updateFailure(status,
                status == 403 && (connection.getHeaderField("X-RateLimit-Remaining") == "0" ||
                    connection.getHeaderField("Retry-After") != null)))
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) return@withContext Update(updateFailure(404))
        val tag = release.getString("tag_name")
        val version = "현재 버전 : v$current"
        if (!newerRelease(current, tag)) return@withContext Update("현재 최신 버전입니다.\n\n$version")
        val page = release.getString("html_url")
        require(page == "https://github.com/$REPOSITORY/releases/tag/$tag")
        val notes = if (release.isNull("body")) "" else release.getString("body")
        Update("새로운 버전이 있습니다.\n\n$version\n최신 버전 : v${tag.trimStart('v', 'V')}\n\n업데이트 내용\n$notes", page)
    } catch (e: CancellationException) { throw e }
    catch (_: java.net.SocketTimeoutException) { Update("서버 응답이 지연되고 있습니다. 다시 시도해 주세요.") }
    catch (_: java.io.IOException) { Update("네트워크 연결을 확인한 뒤 다시 시도해 주세요.") }
    catch (_: Exception) { Update("배포 버전 정보가 올바르지 않습니다.") }
}

@Composable
internal fun UpdateCheck(version: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Update?>(null) }
    SettingsItem("업데이트 확인", R.drawable.ic_budget_search, !checking) {
        if (!checking) {
            checking = true
            scope.launch {
                try { result = checkRelease(version) } finally { checking = false }
            }
        }
    }
    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
    result?.let { update ->
        AlertDialog(onDismissRequest = { result = null },
            text = { Text(update.message, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton({
                    result = null
                    if (update.page != null) try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.page)))
                    } catch (_: android.content.ActivityNotFoundException) {
                        result = Update("다운로드 페이지를 열 브라우저가 없습니다.")
                    }
                }) { Text(if (update.page == null) "확인" else "업데이트") }
            },
            dismissButton = { if (update.page != null) TextButton({ result = null }) { Text("나중에") } }
        )
    }
}
