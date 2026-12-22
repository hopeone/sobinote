package com.hopeone.ollibudget.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow

// 저장 코드는 화면 이름과 독립적이다. 미수령 매출은 현금 흐름 합계에서 분리한다.
enum class TransactionType(val code: String, val label: String) {
    // 기존 거래와 분류가 저장한 코드값을 유지한다.
    SALES("sales", "수입"), PURCHASE("purchase", "지출"), DAILY_SALES("daily_sales", "매출")
}

@Entity(tableName = "categories", indices = [Index("type")])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val name: String,
    val position: Int = 0,
    val active: Boolean = true
)

@Entity(tableName = "payment_methods", indices = [Index("type")])
data class PaymentMethod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val name: String,
    val position: Int = 0,
    val active: Boolean = true
)

@Entity(tableName = "vendors")
data class Vendor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val active: Boolean = true
)

// 거래는 분류·거래수단·거래처의 키를 참조한다. 사진 원본은 파일에 두고 이름만 기록한다.
@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = PaymentMethod::class, parentColumns = ["id"], childColumns = ["paymentMethodId"]),
        ForeignKey(entity = Vendor::class, parentColumns = ["id"], childColumns = ["vendorId"])
    ],
    indices = [Index("day", "type"), Index("categoryId"), Index("paymentMethodId"), Index("vendorId")]
)
data class BudgetEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val day: Long,
    val description: String,
    val amount: Long,
    val categoryId: Long? = null,
    val paymentMethodId: Long? = null,
    val vendorId: Long? = null,
    val memo: String = "",
    val receiptName: String? = null,
    val savedAt: Long? = null
)

@Entity(tableName = "last_payment_methods")
data class LastPaymentMethod(@PrimaryKey val type: String, val methodId: Long?)

@Dao
interface BudgetDao {
    @Query("SELECT * FROM last_payment_methods")
    fun lastPaymentMethods(): Flow<List<LastPaymentMethod>>

    @Upsert suspend fun saveLastPaymentMethod(row: LastPaymentMethod)

    @Transaction
    suspend fun createEntries(rows: List<BudgetEntry>, savedAt: Long) {
        insertEntries(rows.map { it.copy(savedAt = savedAt) })
        rows.groupBy { it.type }.forEach { (type, entries) ->
            saveLastPaymentMethod(LastPaymentMethod(type, entries.last().paymentMethodId))
        }
    }

    @Transaction
    suspend fun updateAndRemember(entry: BudgetEntry) {
        updateEntry(entry)
        saveLastPaymentMethod(LastPaymentMethod(entry.type, entry.paymentMethodId))
    }
    @Query("SELECT * FROM categories ORDER BY position, id")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM payment_methods ORDER BY position, id")
    fun paymentMethods(): Flow<List<PaymentMethod>>

    @Query("SELECT * FROM vendors ORDER BY name, id")
    fun vendors(): Flow<List<Vendor>>

    @Upsert suspend fun saveCategories(rows: List<Category>)
    @Upsert suspend fun savePaymentMethods(rows: List<PaymentMethod>)
    @Upsert suspend fun saveVendor(row: Vendor)
    @Insert suspend fun insertEntries(rows: List<BudgetEntry>)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun categoryCount(): Int

    @Query("SELECT COUNT(*) FROM payment_methods")
    suspend fun paymentMethodCount(): Int

    @Transaction
    suspend fun seedDefaults() {
        if (categoryCount() == 0) {
            val names = mapOf(
                TransactionType.SALES to listOf("카드사 정산", "배달의민족 정산", "쿠팡이츠 정산", "요기요 정산", "현금 수입"),
                TransactionType.PURCHASE to listOf("야채", "육류", "계란", "양념", "식자재", "공과금", "임대료", "소모품", "기타 경비"),
                TransactionType.DAILY_SALES to listOf("홀 카드", "홀 현금", "배달의민족", "쿠팡이츠", "요기요")
            )
            saveCategories(names.flatMap { (type, labels) ->
                labels.mapIndexed { position, name -> Category(type = type.code, name = name, position = position) }
            })
        }
        if (paymentMethodCount() == 0) {
            savePaymentMethods(TransactionType.entries.flatMap { type ->
                listOf("카드", "현금", "계좌이체").mapIndexed { position, name ->
                    PaymentMethod(type = type.code, name = name, position = position)
                }
            })
        }
    }

    @Update suspend fun updateEntry(entry: BudgetEntry)
    @Delete suspend fun deleteEntry(entry: BudgetEntry)

    @Query("SELECT * FROM entries ORDER BY day DESC, id DESC")
    fun entries(): kotlinx.coroutines.flow.Flow<List<BudgetEntry>>

    // 비교 화면을 본 뒤 다른 작업에서 거래가 변경됐다면 교체를 중단한다.
    @Query("SELECT * FROM entries ORDER BY day DESC, id DESC")
    suspend fun restoreSnapshot(): List<BudgetEntry>
}

@Database(
    entities = [BudgetEntry::class, Category::class, PaymentMethod::class, Vendor::class, LastPaymentMethod::class],
    version = 3,
    exportSchema = true
)
abstract class BudgetDatabase : RoomDatabase() {
    abstract fun budgetDao(): BudgetDao

    // 개발 도구가 실제로 생성해 기록한 ID만 지운다. 문구나 금액으로 사용자 거래를 추정하지 않는다.
    internal suspend fun removeLegacySamples() = withContext(Dispatchers.IO) {
        withTransaction {
            val sql = openHelper.writableDatabase
            val tracked = sql.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name='debug_sample_entry_ids'")
                .use { it.moveToFirst() }
            if (tracked) {
                sql.execSQL("DELETE FROM entries WHERE id IN (SELECT id FROM debug_sample_entry_ids)")
                sql.execSQL("DROP TABLE debug_sample_entry_ids")
            }
        }
    }

    companion object {
        @Volatile private var instance: BudgetDatabase? = null

        internal val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN receiptName TEXT")
            }
        }

        internal val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN savedAt INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS last_payment_methods (type TEXT NOT NULL PRIMARY KEY, methodId INTEGER)"
                )
                // 기존 거래는 저장 시각이 없으므로 각 유형에서 마지막으로 등록된 행을 사용한다.
                db.execSQL(
                    """
                    INSERT INTO last_payment_methods (type, methodId)
                    SELECT type, paymentMethodId FROM entries
                    WHERE id IN (SELECT MAX(id) FROM entries GROUP BY type)
                    """.trimIndent()
                )
            }
        }

        fun get(context: Context): BudgetDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, BudgetDatabase::class.java, "ollibudget.db"
            ).addMigrations(migration1To2, migration2To3).build().also { instance = it }
        }
    }
}
