package com.hopeone.ollibudget

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.LastPaymentMethod
import com.hopeone.ollibudget.data.TransactionType
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RevisionStorageTest {
    @Test
    fun newAndEditedEntriesPreserveFirstSaveTimeAndDefaultsSurviveReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "revision-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, BudgetDatabase::class.java, name).build()
        val income = TransactionType.SALES.code
        val sales = TransactionType.DAILY_SALES.code
        try {
            val database = open()
            val expected: Set<LastPaymentMethod>
            try {
                val dao = database.budgetDao()
                dao.seedDefaults()
                val methods = dao.paymentMethods().first()
                val incomeCard = methods.first { it.type == income }
                val incomeCash = methods.first { it.type == income && it.id != incomeCard.id }
                val salesCard = methods.first { it.type == sales }
                val entry = BudgetEntry(type = income, day = 123L, description = "정산", amount = 1_000,
                    paymentMethodId = incomeCard.id)
                dao.createEntries(listOf(entry), 100L)
                dao.createEntries(listOf(entry.copy(type = sales, paymentMethodId = salesCard.id)), 200L)
                val original = dao.entries().first().single { it.type == income }
                dao.updateAndRemember(original.copy(description = "정산 수정", paymentMethodId = incomeCash.id))
                assertEquals(100L, dao.entries().first().single { it.type == income }.savedAt)
                assertEquals(200L, dao.entries().first().single { it.type == sales }.savedAt)

                val failed = runCatching { dao.createEntries(listOf(entry.copy(paymentMethodId = Long.MAX_VALUE)), 300L) }
                assertTrue(failed.isFailure)
                assertEquals(2, dao.entries().first().size)
                expected = setOf(LastPaymentMethod(income, incomeCash.id), LastPaymentMethod(sales, salesCard.id))
            } finally {
                database.close()
            }
            val reopened = open()
            try {
                val dao = reopened.budgetDao()
                assertEquals(expected, dao.lastPaymentMethods().first().toSet())
                val edited = dao.entries().first().single { it.type == income }
                assertEquals("정산 수정", edited.description)
                dao.deleteEntry(edited)
                assertEquals(listOf(sales), dao.entries().first().map { it.type })
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
