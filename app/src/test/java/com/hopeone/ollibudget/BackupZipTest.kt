package com.hopeone.ollibudget

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupZipTest {
    @get:Rule val folder = TemporaryFolder()

    private fun archive(vararg files: Pair<String, String>): File {
        val zip = folder.newFile()
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((path, value) in files) {
                out.putNextEntry(ZipEntry(path))
                out.write(value.toByteArray())
                out.closeEntry()
            }
        }
        return zip
    }

    @Test fun extractsManifestAndPhotoBytes() {
        val stage = folder.newFolder()
        unpack(archive("budget.json" to "{}", "receipts/a.jpg" to "sample"), stage)
        assertEquals("{}", File(stage, "budget.json").readText())
        assertEquals("sample", File(stage, "a.jpg").readText())
    }

    @Test fun rejectsTruncationEmptyMissingAndTraversal() {
        val broken = archive("budget.json" to "{}")
        broken.writeBytes(broken.readBytes().dropLast(10).toByteArray())
        for (file in listOf(broken, archive(), archive("budget.json" to ""),
            archive("receipts/a.jpg" to "x"), archive("budget.json" to "{}", "receipts/../escape" to "x"))) {
            assertTrue(runCatching { unpack(file, folder.newFolder()) }.isFailure)
        }
        assertFalse(File(folder.root, "escape").exists())
    }

    @Test fun rejectsChangedChecksumAndExcessBytes() {
        val zip = archive("budget.json" to "{}")
        val bytes = zip.readBytes()
        // 중앙 디렉터리 첫 항목의 CRC만 변경해 압축 데이터가 풀려도 차단되는지 확인한다.
        val offset = bytes.size - 22 - 46 - "budget.json".length + 16
        bytes[offset] = (bytes[offset].toInt() xor 1).toByte()
        zip.writeBytes(bytes)
        assertTrue(runCatching { unpack(zip, folder.newFolder()) }.isFailure)
        assertTrue(runCatching { byteArrayOf(1, 2).inputStream().copyLimited(java.io.ByteArrayOutputStream(), 1) }.isFailure)
    }
}
