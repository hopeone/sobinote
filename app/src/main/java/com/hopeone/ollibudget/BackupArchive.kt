package com.hopeone.ollibudget

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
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
import java.util.zip.ZipInputStream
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

internal class BackupConflict : Exception("기존 거래와 충돌해 복원을 중단했습니다.")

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

// 테이블을 한 시점에 읽고 영수증 원본만 함께 묶는다. 인증 정보와 기기별 동기화 상태는 저장하지 않는다.
internal class BackupArchive(private val context: Context, private val database: BudgetDatabase = BudgetDatabase.get(context)) {
    private val receipts = File(context.filesDir, "receipts")
    private val preferences = context.getSharedPreferences("budget_settings", Context.MODE_PRIVATE)

    suspend fun write(target: File) = withContext(Dispatchers.IO) {
        val manifest = database.withTransaction {
            val db = database.openHelper.writableDatabase
            JSONObject().put("version", 1).put("darkTheme", preferences.getBoolean("dark_theme", false)).apply {
                for ((table, columns) in tables) {
                    put(table, JSONArray().apply {
                        db.query("SELECT ${columns.joinToString()} FROM $table ORDER BY ${columns.first()}")
                            .use { cursor -> while (cursor.moveToNext()) put(cursor.row(columns)) }
                    })
                }
            }
        }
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
    }

    // 압축을 임시 영역에서 검증한 뒤 기존 파일을 덮어쓰지 않고, 거래는 한 트랜잭션에서 추가한다.
    suspend fun restore(archive: File) = withContext(Dispatchers.IO) {
        val stage = Files.createTempDirectory(context.cacheDir.toPath(), "budget-restore-").toFile()
        val created = mutableListOf<File>()
        var committed = false
        try {
            unpack(archive, stage)
            val manifest = JSONObject(File(stage, "budget.json").readText())
            require(manifest.getInt("version") == 1)
            val darkTheme = manifest.getBoolean("darkTheme")
            val names = manifest.photoNames()
            require(stage.list()?.toSet() == names + "budget.json")
            withContext(NonCancellable) {
                database.withTransaction {
                    val db = database.openHelper.writableDatabase
                    val categories = mergeDimensions(db, manifest, "categories")
                    val methods = mergeDimensions(db, manifest, "payment_methods")
                    val vendors = mergeDimensions(db, manifest, "vendors")
                    val entries = manifest.getJSONArray("entries")
                    for (index in 0 until entries.length()) {
                        val row = entries.getJSONObject(index)
                        row.remap("categoryId", categories)
                        row.remap("paymentMethodId", methods)
                        row.remap("vendorId", vendors)
                        val columns = tables.getValue("entries")
                        val id = row.getLong("id")
                        require(id > 0 && row.getString("type") in setOf("sales", "purchase", "daily_sales"))
                        LocalDate.ofEpochDay(row.getLong("day"))
                        val existing = db.query("SELECT * FROM entries WHERE id = ?", arrayOf(id)).use {
                            if (it.moveToFirst()) it.row(columns) else null
                        }
                        if (existing == null) db.insertRow("entries", row)
                        else if (!columns.all { sameValue(existing.get(it), row.get(it)) }) throw BackupConflict()
                    }
                    val last = manifest.getJSONArray("last_payment_methods")
                    for (index in 0 until last.length()) {
                        val row = last.getJSONObject(index)
                        row.remap("methodId", methods)
                        db.insertRow("last_payment_methods", row, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    if (names.isNotEmpty()) check(receipts.isDirectory || receipts.mkdirs())
                    for (name in names) {
                        val source = File(stage, name)
                        val destination = File(receipts, name)
                        if (destination.exists()) {
                            if (!source.digest().contentEquals(destination.digest())) throw BackupConflict()
                        } else {
                            Files.move(source.toPath(), destination.toPath())
                            created.add(destination)
                        }
                    }
                }
                committed = true
                preferences.edit().putBoolean("dark_theme", darkTheme).apply()
                darkTheme
            }
        } finally {
            if (!committed) created.forEach { it.delete() }
            stage.deleteRecursively()
        }
    }
}

private fun unpack(archive: File, stage: File) {
    var remaining = MAX_BACKUP_BYTES
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            require(!entry.isDirectory)
            val filename = if (entry.name == "budget.json") entry.name else {
                require(entry.name.startsWith("receipts/"))
                entry.name.removePrefix("receipts/").also { require(validReceipt(it)) }
            }
            val target = File(stage, filename)
            require(target.createNewFile())
            val limit = if (filename == "budget.json") minOf(remaining, MAX_MANIFEST_BYTES) else remaining
            remaining -= target.outputStream().use { zip.copyLimited(it, limit) }
            zip.closeEntry()
        }
    }
}

private fun sameValue(left: Any, right: Any): Boolean =
    if (left is Number && right is Number) left.toLong() == right.toLong() else left == right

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
    table: String, row: JSONObject, conflict: Int = SQLiteDatabase.CONFLICT_ABORT, ignoreId: Boolean = false
): Long {
    val values = ContentValues()
    for (column in tables.getValue(table)) {
        if (ignoreId && column == "id") continue
        when (val value = row.get(column)) {
            JSONObject.NULL -> values.putNull(column)
            is String -> values.put(column, value)
            is Int -> values.put(column, value.toLong())
            is Long -> values.put(column, value)
            else -> error("지원하지 않는 값")
        }
    }
    return insert(table, conflict, values)
}

// 분류 ID가 다른 기기에서 겹쳐도 기존 분류를 바꾸지 않고, 동일한 정의가 있으면 같은 키를 재사용한다.
private fun mergeDimensions(db: SupportSQLiteDatabase, manifest: JSONObject, table: String): Map<Long, Long> {
    val columns = tables.getValue(table)
    val rows = manifest.getJSONArray(table)
    return buildMap {
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val id = row.getLong("id")
            require(id > 0 && !containsKey(id))
            // 이름과 사용 상태가 같은 로컬 분류를 재사용한다. 정렬 차이만으로 중복 분류를 만들지 않는다.
            val keys = columns.drop(1).filterNot { it == "position" }
            val match = db.query(
                "SELECT id FROM $table WHERE ${keys.joinToString(" AND ") { "$it = ?" }} ORDER BY id LIMIT 1",
                keys.map { row.get(it) }.toTypedArray()
            ).use { if (it.moveToFirst()) it.getLong(0) else null }
            put(id, match ?: db.insertRow(table, row, ignoreId = true))
        }
    }
}

private fun JSONObject.remap(column: String, ids: Map<Long, Long>) {
    if (!isNull(column)) put(column, ids.getValue(getLong(column)))
}

private fun File.digest(): ByteArray {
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
