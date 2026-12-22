package com.hopeone.ollibudget

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.util.zip.ZipFile
import java.util.UUID
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hopeone.ollibudget.data.BudgetDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.CheckedInputStream
import java.util.zip.CRC32
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val tables = linkedMapOf(
    "categories" to listOf("id", "type", "name", "position", "active"),
    "payment_methods" to listOf("id", "type", "name", "position", "active"),
    "vendors" to listOf("id", "name", "active"),
    "entries" to listOf("id", "type", "day", "description", "amount", "categoryId", "paymentMethodId", "vendorId", "memo", "receiptName", "savedAt"),
    "last_payment_methods" to listOf("type", "methodId")
)
internal const val MAX_BACKUP_BYTES = 512L * 1024 * 1024
private const val MAX_MANIFEST_BYTES = 16L * 1024 * 1024


internal fun InputStream.copyLimited(output: OutputStream, limit: Long): Long {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val count = read(buffer)
        if (count == -1) return total
        total += count
        require(total <= limit) { "백업 크기 제한 초과" }
        output.write(buffer, 0, count)
    }
}


internal class EmptyBackup : Exception()
internal class SafetyFailure(cause: Exception) : Exception(cause)
internal class ChangedData : Exception()

internal data class BackupInfo(
    val device: String, val model: String, val created: Instant, val app: String,
    val version: Int, val count: Int, val first: Long?, val last: Long?, val bytes: Long,
    val counts: Map<String, Int> = emptyMap()
) {
    // Drive 파일 크기는 업로드 완료 후 files.size에서 읽어 ZIP 자체 크기와 대조한다.
    fun properties() = JSONObject().put("kind", "olli-budget-v1").put("device", device)
        .put("model", model).put("created", created.toString()).put("app", app)
        .put("format", version).put("count", count).put("first", first).put("last", last)
        .apply { counts.forEach { (type, value) -> put(type, value) } }

    fun filename(): String {
        val time = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", java.util.Locale.ROOT)
            .withZone(ZoneId.systemDefault()).format(created)
        val safeModel = model.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "Sobinote_${time}_${safeModel}_${UUID.randomUUID()}.zip"
    }
}

private val types = com.hopeone.ollibudget.data.TransactionType.entries.map { it.code }

private fun JSONObject.info(bytes: Long, fallback: BackupInfo? = null): BackupInfo {
    val entries = getJSONArray("entries")
    val counts = types.associateWith { 0 }.toMutableMap()
    var first: Long? = null
    var last: Long? = null
    for (i in 0 until entries.length()) {
        val row = entries.getJSONObject(i)
        val type = row.getString("type")
        counts[type] = counts.getValue(type) + 1
        val day = row.getLong("day")
        first = minOf(first ?: day, day)
        last = maxOf(last ?: day, day)
    }
    val meta = optJSONObject("metadata") ?: JSONObject()
    return BackupInfo(meta.optString("device", fallback?.device ?: "이전 기기"),
        meta.optString("model", fallback?.model.orEmpty()),
        if (meta.has("created")) Instant.parse(meta.getString("created")) else fallback?.created ?: Instant.EPOCH,
        meta.optString("app", fallback?.app.orEmpty()), getInt("version"), entries.length(), first, last, bytes, counts)
}

// 같은 계정의 다른 기기에서도 거래 ID와 최초 저장 시각을 그대로 사용한다.
internal class BackupArchive(private val context: Context, private val database: BudgetDatabase = BudgetDatabase.get(context)) {
    private val receipts = File(context.filesDir, "receipts")
    private val safety = File(context.noBackupFilesDir, "safety")
    private val preferences = context.getSharedPreferences("budget_settings", Context.MODE_PRIVATE)

    private fun snapshot(db: SupportSQLiteDatabase): JSONObject {
        val device = context.getSharedPreferences("drive_sync", Context.MODE_PRIVATE)
            .getString("device", android.os.Build.MODEL).orEmpty()
        val data = JSONObject().put("version", 2).put("darkTheme", preferences.getBoolean("dark_theme", false))
        for ((table, columns) in tables) {
            data.put(table, JSONArray().apply {
                db.query("SELECT ${columns.joinToString()} FROM $table ORDER BY ${columns.first()}")
                    .use { cursor -> while (cursor.moveToNext()) put(cursor.row(columns)) }
            })
        }
        val info = data.info(0).copy(device = device, model = android.os.Build.MODEL,
            created = Instant.now(), app = installedVersion(context))
        return data.put("metadata", info.properties())
    }

    suspend fun write(target: File) = withContext(Dispatchers.IO) {
        val data = database.withTransaction { snapshot(database.openHelper.writableDatabase) }
        if (data.getJSONArray("entries").length() == 0) throw EmptyBackup()
        pack(target, data)
        inspect(target)
    }

    private fun pack(target: File, manifest: JSONObject) {
        val names = manifest.photoNames()
        val metadata = manifest.toString().toByteArray()
        require(metadata.size <= MAX_MANIFEST_BYTES)
        ZipOutputStream(target.outputStream().buffered()).use { archive ->
            archive.putNextEntry(ZipEntry("budget.json"))
            archive.write(metadata)
            archive.closeEntry()
            var remaining = MAX_BACKUP_BYTES - metadata.size
            for (name in names) {
                archive.putNextEntry(ZipEntry("receipts/$name"))
                remaining -= File(receipts, name).inputStream().use { it.copyLimited(archive, remaining) }
                archive.closeEntry()
            }
        }
        java.io.RandomAccessFile(target, "rw").use { it.fd.sync() }
    }

    suspend fun localFiles() = withContext(Dispatchers.IO) {
        safety.listFiles().orEmpty().filter { it.extension == "zip" }.sortedByDescending { it.lastModified() }
    }

    suspend fun inspect(file: File, fallback: BackupInfo? = null): BackupInfo = withContext(Dispatchers.IO) {
        staged(file) { manifest, _ ->
            if (manifest.getJSONArray("entries").length() == 0) throw EmptyBackup()
            manifest.info(file.length(), fallback)
        }
    }

    // 먼저 압축 전체를 검사한다. 확인창 이후 실제 교체 직전에도 같은 검사를 반복한다.
    private suspend fun <T> staged(file: File, block: suspend (JSONObject, File) -> T): T {
        val stage = Files.createTempDirectory(context.cacheDir.toPath(), "budget-restore-").toFile()
        try {
            unpack(file, stage)
            val data = JSONObject(File(stage, "budget.json").readText(Charsets.UTF_8))
            data.validate()
            val names = data.photoNames()
            require(stage.list()?.toSet() == names + "budget.json")
            names.forEach { name ->
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(File(stage, name).path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0)
            }
            return block(data, stage)
        } finally { stage.deleteRecursively() }
    }

    // 임시 ZIP을 다시 읽어 원본과 대조하고 같은 디렉터리에서 원자적으로 공개한다.
    private suspend fun protect(current: JSONObject) {
        try {
            check(safety.isDirectory || safety.mkdirs())
            val temp = File.createTempFile("saving-", ".tmp", safety)
            try {
                pack(temp, current)
                staged(temp) { data, stage ->
                    check(data.toString() == current.toString())
                    for (name in data.photoNames()) check(File(stage, name).digest().contentEquals(File(receipts, name).digest()))
                }
                Files.move(temp.toPath(), File(safety, current.info(temp.length()).filename()).toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } finally { temp.delete() }
        } catch (error: Exception) { throw SafetyFailure(error) }
    }

    suspend fun restore(archive: File, expected: List<com.hopeone.ollibudget.data.BudgetEntry>? = null) =
        withContext(Dispatchers.IO) {
            staged(archive) { data, stage ->
                if (data.getJSONArray("entries").length() == 0) throw EmptyBackup()
                val dark = data.getBoolean("darkTheme")
                withContext(NonCancellable) {
                    database.withTransaction {
                        val db = database.openHelper.writableDatabase
                        if (expected != null && database.budgetDao().restoreSnapshot() != expected) throw ChangedData()
                        protect(snapshot(db))
                        // 원본 사진에는 손대지 않는다. 같은 이름에 다른 사진이 있으면 새 이름으로 연결한다.
                        val mapping = mutableMapOf<String, String>()
                        for (name in data.photoNames()) {
                            check(receipts.isDirectory || receipts.mkdirs())
                            val source = File(stage, name)
                            var target = File(receipts, name)
                            if (target.exists() && !target.digest().contentEquals(source.digest())) {
                                target = File(receipts, "${UUID.randomUUID()}.jpg")
                                mapping[name] = target.name
                            }
                            if (!target.exists()) {
                                Files.move(source.toPath(), target.toPath())
                                java.io.RandomAccessFile(target, "rw").use { it.fd.sync() }
                            }
                        }
                        val rows = data.getJSONArray("entries")
                        for (i in 0 until rows.length()) {
                            val row = rows.getJSONObject(i)
                            if (!row.isNull("receiptName")) row.put("receiptName",
                                row.getString("receiptName").split('|').joinToString("|") { mapping[it] ?: it })
                        }
                        // 외래키 역순으로 비운 뒤 부모부터 넣는다. 검증 실패 시 Room이 전부 롤백한다.
                        for (table in tables.keys.reversed()) db.execSQL("DELETE FROM $table")
                        for (table in tables.keys) {
                            val records = data.getJSONArray(table)
                            for (i in 0 until records.length()) db.insertRow(table, records.getJSONObject(i))
                        }
                        val result = snapshot(db)
                        for (table in tables.keys) check(result.getJSONArray(table).length() == data.getJSONArray(table).length())
                        check(result.getJSONArray("entries").totals() == rows.totals())
                        check(result.photoNames().all { File(receipts, it).isFile })
                    }
                    preferences.edit().putBoolean("dark_theme", dark).apply()
                    dark
                }
            }
        }
}

private fun JSONArray.totals() = types.associateWith { type ->
    (0 until length()).map { getJSONObject(it) }.filter { it.getString("type") == type }
        .let { rows -> rows.size to rows.sumOf { it.getLong("amount").toBigInteger() } }
}

// 형식 1은 기존 budget.json, 형식 2는 생성 기기와 집계 메타데이터를 추가한다.
private fun JSONObject.validate() {
    require(get("version") in listOf(1, 2) && get("darkTheme") is Boolean)
    val ids = mutableMapOf<String, Set<Long>>()
    require(getJSONArray("categories").length() > 0 && getJSONArray("payment_methods").length() > 0)
    val nullable = setOf("categoryId", "paymentMethodId", "vendorId", "receiptName", "savedAt", "methodId")
    for ((name, columns) in tables) {
        val rows = getJSONArray(name)
        val keys = mutableSetOf<Long>()
        val lastTypes = mutableSetOf<String>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            for (column in columns) {
                val value = row.get(column)
                if (value == JSONObject.NULL && column in nullable) continue
                if (column in listOf("name", "type", "description", "memo", "receiptName")) require(value is String)
                else require(value is Int || value is Long)
            }
            if ("id" in columns) require(row.getLong("id") > 0 && keys.add(row.getLong("id")))
            if ("type" in columns) require(row.getString("type") in types)
            if ("active" in columns) require(row.getLong("active") in 0L..1L)
            if (name == "last_payment_methods") require(lastTypes.add(row.getString("type")))
            if (name == "entries") {
                LocalDate.ofEpochDay(row.getLong("day"))
                require(row.getLong("amount") > 0)
            }
            fun reference(key: String, table: String) {
                if (!row.isNull(key)) require(row.getLong(key) in ids.getValue(table))
            }
            reference("categoryId", "categories")
            reference("paymentMethodId", "payment_methods")
            reference("vendorId", "vendors")
            reference("methodId", "payment_methods")
        }
        ids[name] = keys
    }
    if (getInt("version") == 2) {
        val metadata = getJSONObject("metadata")
        require(metadata.getString("device").isNotBlank() && metadata.getString("model").isNotBlank())
        require(metadata.getString("app").isNotBlank() && metadata.has("created"))
        val actual = info(0).properties()
        actual.keys().forEach { require(metadata.getString(it) == actual.getString(it)) }
    }
}

// 중앙 디렉터리가 잘린 ZIP도 거부한다. 압축 해제 크기, 중복 경로와 각 파일 CRC를 확인한다.
internal fun unpack(archive: File, stage: File) {
    require(archive.length() in 1..(MAX_BACKUP_BYTES + 8 * 1024 * 1024))
    var remaining = MAX_BACKUP_BYTES
    ZipFile(archive).use { zip ->
        for (entry in zip.entries().asSequence()) {
            require(!entry.isDirectory)
            val filename = if (entry.name == "budget.json") entry.name else {
                require(entry.name.startsWith("receipts/"))
                entry.name.removePrefix("receipts/").also { require(validReceipt(it)) }
            }
            val target = File(stage, filename)
            require(target.createNewFile())
            val limit = if (filename == "budget.json") minOf(remaining, MAX_MANIFEST_BYTES) else remaining
            require(entry.size in 1..limit)
            CheckedInputStream(zip.getInputStream(entry), CRC32()).use { input ->
                val size = target.outputStream().use { input.copyLimited(it, limit) }
                require(size == entry.size && input.checksum.value == entry.crc)
                remaining -= size
            }
        }
        require(File(stage, "budget.json").isFile)
    }
}

private fun validReceipt(name: String) = name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")) && name != "budget.json"

private fun JSONObject.photoNames(): Set<String> = buildSet {
    val entries = getJSONArray("entries")
    for (index in 0 until entries.length()) {
        val row = entries.getJSONObject(index)
        if (!row.isNull("receiptName")) {
            val names = row.getString("receiptName").split('|')
            require(names.all(::validReceipt))
            addAll(names)
        }
    }
}

private fun Cursor.row(columns: List<String>) = JSONObject().apply {
    for (key in columns) {
        val index = getColumnIndexOrThrow(key)
        put(key, when (getType(index)) {
            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
            Cursor.FIELD_TYPE_INTEGER -> getLong(index)
            Cursor.FIELD_TYPE_STRING -> getString(index)
            else -> error("지원하지 않는 열 형식")
        })
    }
}

private fun SupportSQLiteDatabase.insertRow(
    table: String, row: JSONObject
): Long {
    val values = ContentValues()
    for (column in tables.getValue(table)) {
        when (val value = row.get(column)) {
            JSONObject.NULL -> values.putNull(column)
            is String -> values.put(column, value)
            is Int -> values.put(column, value.toLong())
            is Long -> values.put(column, value)
            else -> error("지원하지 않는 값")
        }
    }
    return insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT, values)
}

internal fun File.digest(): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { stream ->
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest()
}
