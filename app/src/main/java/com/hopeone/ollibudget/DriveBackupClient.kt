package com.hopeone.ollibudget

import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class DriveBackup(val id: String, val info: BackupInfo, val checksum: String)

internal class DriveFailure(val status: Int) : Exception()

// 앱 전용 폴더에 날짜별 스냅샷을 둔다. OAuth 토큰은 메모리에서 HTTPS 헤더에만 사용한다.
internal class DriveBackupClient(private val token: String) {
    suspend fun accountEmail(): String = withContext(Dispatchers.IO) {
        connect("https://openidconnect.googleapis.com/v1/userinfo").request { response().getString("email") }
    }

    suspend fun list(): List<DriveBackup> = withContext(Dispatchers.IO) {
        buildList {
            var page: String? = null
            do {
                val url = Uri.parse("$API/files").buildUpon()
                    .appendQueryParameter("spaces", "appDataFolder")
                    .appendQueryParameter("q", "trashed = false and appProperties has { key='kind' and value='olli-budget-v1' }")
                    .appendQueryParameter("fields", "nextPageToken,files(id,createdTime,appProperties,size,sha256Checksum)")
                    .appendQueryParameter("orderBy", "createdTime desc")
                    .appendQueryParameter("pageSize", "100")
                page?.let { url.appendQueryParameter("pageToken", it) }
                val body = connect(url.toString()).request { response() }
                val files = body.optJSONArray("files") ?: JSONArray()
                for (index in 0 until files.length()) {
                    val file = files.getJSONObject(index)
                    val props = file.getJSONObject("appProperties")
                    val info = BackupInfo(
                        props.optString("device", "이름 없는 기기"), props.optString("model"),
                        java.time.Instant.parse(props.optString("created", file.getString("createdTime"))),
                        props.optString("app"), props.optInt("format", 1), props.optInt("count", -1),
                        props.optString("first").toLongOrNull(), props.optString("last").toLongOrNull(),
                        file.getLong("size")
                    )
                    add(DriveBackup(file.getString("id"), info, file.optString("sha256Checksum")))
                }
                page = body.optString("nextPageToken").ifBlank { null }
            } while (page != null)
        }
    }

    // 큰 사진 백업을 메모리에 올리지 않고 Drive의 재개 가능 업로드 세션으로 전송한다.
    suspend fun upload(file: File, info: BackupInfo) = withContext(Dispatchers.IO) {
        val props = info.properties()
        // Drive의 appProperties는 문자열 쌍만 허용한다.
        props.keys().asSequence().toList().forEach { props.put(it, props.getString(it)) }
        val metadata = JSONObject().put("name", info.filename()).put("parents", JSONArray().put("appDataFolder"))
            .put("appProperties", props)
        val session = connect("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable", "POST").request {
            val bytes = metadata.toString().toByteArray()
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", "application/zip")
            setRequestProperty("X-Upload-Content-Length", file.length().toString())
            setFixedLengthStreamingMode(bytes.size)
            doOutput = true
            outputStream.use { it.write(bytes) }
            checkSuccess()
            checkNotNull(getHeaderField("Location"))
        }
        val url = URL(session)
        require(url.protocol == "https" && url.host == "www.googleapis.com")
        connect(session, "PUT").request {
            setRequestProperty("Content-Type", "application/zip")
            setFixedLengthStreamingMode(file.length())
            doOutput = true
            outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
            checkSuccess()
        }
    }

    suspend fun download(item: DriveBackup, file: File) = withContext(Dispatchers.IO) {
        connect("$API/files/${Uri.encode(item.id)}?alt=media").request {
            checkSuccess()
            inputStream.use { input -> file.outputStream().use { input.copyLimited(it, MAX_BACKUP_BYTES + 8 * 1024 * 1024) } }
            require(file.length() == item.info.bytes)
            if (item.checksum.isNotBlank()) {
                val actual = file.digest().joinToString("") { "%02x".format(it) }
                require(actual.equals(item.checksum, ignoreCase = true))
            }
        }
    }

    private fun connect(url: String, method: String = "GET") = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 60_000
        instanceFollowRedirects = false
        setRequestProperty("Authorization", "Bearer $token")
    }

    private inline fun <T> HttpURLConnection.request(block: HttpURLConnection.() -> T): T =
        try { block() } finally { disconnect() }

    private fun HttpURLConnection.checkSuccess() {
        if (responseCode !in 200..299) throw DriveFailure(responseCode)
    }

    private fun HttpURLConnection.response(): JSONObject {
        checkSuccess()
        return inputStream.bufferedReader().use { JSONObject(it.readText()) }
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"

    }
}
