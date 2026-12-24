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

// 공개 배포 페이지를 고정해 외부 JSON이 임의 주소로 이동시키지 못하게 한다.
internal const val RELEASE_PAGE = "https://github.com/$REPOSITORY/releases/latest"
internal fun newerRelease(current: Long, remote: Long): Boolean {
    require(remote > 0)
    return remote > current
}

private data class Update(val message: String, val page: String? = null)

private suspend fun checkRelease(current: Long): Update = withContext(Dispatchers.IO) {
    try {
        val connection = URL("https://olli.co.kr/sobinote/version.json").openConnection() as HttpURLConnection
        val release = try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            when (val code = connection.responseCode) {
                200 -> Unit
                404, 204 -> return@withContext Update("서버에 버전 정보가 등록되지 않았습니다.")
                else -> return@withContext Update("버전 서버 오류 ($code). 잠시 후 다시 시도해 주세요.")
            }
            val body = connection.inputStream.bufferedReader().use { reader ->
                buildString {
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(length + count <= 65536)
                        append(buffer, 0, count)
                    }
                }
            }
            JSONObject(body)
        } finally { connection.disconnect() }
        val code = release.get("versionCode")
        require(code is Int || code is Long)
        val name = release.get("versionName") as String
        require(name.isNotBlank() && release.get("downloadUrl") == RELEASE_PAGE)
        java.time.LocalDate.parse(release.get("releaseDate") as String)
        val notes = release.getJSONArray("releaseNotes")
        val changes = (0 until notes.length()).joinToString("\n") { "• " + (notes.get(it) as String) }
        if (!newerRelease(current, (code as Number).toLong())) return@withContext Update("현재 최신 버전입니다.")
        Update("새 버전 v$name\n\n$changes", RELEASE_PAGE)
    } catch (e: CancellationException) { throw e }
    catch (_: java.net.SocketTimeoutException) { Update("서버 응답이 지연되고 있습니다. 다시 시도해 주세요.") }
    catch (_: java.io.IOException) { Update("네트워크 연결을 확인한 뒤 다시 시도해 주세요.") }
    catch (_: Exception) { Update("배포 버전 정보가 올바르지 않습니다.") }
}

@Composable
internal fun UpdateCheck() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Update?>(null) }
    SettingsItem("업데이트 확인", R.drawable.ic_budget_search, !checking) {
        if (!checking) {
            checking = true
            scope.launch {
                try {
                    val manager = context.packageManager
                    val id = context.packageName
                    @Suppress("DEPRECATION")
                    val installer = if (android.os.Build.VERSION.SDK_INT >= 30)
                        manager.getInstallSourceInfo(id).installingPackageName else manager.getInstallerPackageName(id)
                    // Play 설치본은 스토어가 해당 계정에 제공하는 버전을 확인한다.
                    if (installer == "com.android.vending") {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
                            .setPackage(installer))
                    } else {
                        val info = manager.getPackageInfo(id, 0)
                        result = checkRelease(androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info))
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { result = Update("설치 버전이나 스토어를 확인할 수 없습니다.") } finally { checking = false }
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
