package com.nivy.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nivy.data.db.migration.Migration130to131_DropUsers
import com.nivy.data.db.migration.Migration131to132_DeleteSoftDeleted
import com.nivy.data.db.migration.Migration135to136_CreditCards
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NivyRoomDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NivyRoomDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate139to140_PaymentNotifications() {
        helper.createDatabase(TestDb, 139).close()

        // Two new tables: Room adds them, and checks the schema.
        val newDb = helper.runMigrationsAndValidate(TestDb, 140, true)

        newDb.execSQL(
            "INSERT INTO payment_sources (kind, id, name, accountId, creditCardId) " +
                "VALUES ('app', 'test.bank', 'Bank', '${UUID.randomUUID()}', NULL)"
        )
        newDb.query("SELECT name FROM payment_sources WHERE kind = 'app' AND id = 'test.bank'").use {
            it.moveToFirst()
            it.getString(0) shouldBe "Bank"
        }
        newDb.query("SELECT COUNT(*) FROM payment_notifications").use {
            it.moveToFirst()
            it.getInt(0) shouldBe 0
        }
        newDb.close()
    }

    @Test
    fun migrate145to146_PaymentNotificationsWithoutTheirText() {
        helper.createDatabase(TestDb, 145).close()

        // The two tables from 140 again, without the notifications' text, and the shops': Room adds them,
        // and checks the schema.
        val newDb = helper.runMigrationsAndValidate(TestDb, 146, true)

        newDb.execSQL(
            "INSERT INTO payment_sources (kind, id, name, accountId, creditCardId, guessed) " +
                "VALUES ('app', 'com.example.bank', 'Bank', '${UUID.randomUUID()}', NULL, 1)"
        )
        newDb.execSQL(
            "INSERT INTO payment_notifications (id, packageName, appName, postTime, keyMark, textMark, outcome, " +
                "way, cents, currency, merchant) VALUES ('${UUID.randomUUID()}', " +
                "'com.example.bank', 'Bank', 1798000000000, 7, 65535, 'Added', 'Spent', 1250, 'EUR', 'Bakery')"
        )
        newDb.query("SELECT * FROM payment_notifications").use {
            it.columnNames.toList() shouldNotContainAnyOf listOf("title", "text")
            it.moveToFirst()
            it.isNull(it.getColumnIndexOrThrow("transactionId")) shouldBe true
        }
        newDb.execSQL("INSERT INTO known_shops (name, transactionId) VALUES ('bakery', '${UUID.randomUUID()}')")
        newDb.query("SELECT title, categoryId FROM known_shops WHERE name = 'bakery'").use {
            it.moveToFirst()
            (it.isNull(0) && it.isNull(1)) shouldBe true
        }
        newDb.close()
    }

    @Test
    fun migrate146to147_APaymentReadBeforeSaysNeitherItsKindOfCardNorWhereItWasPut() {
        val insert = "INSERT INTO payment_notifications (id, packageName, postTime, keyMark, outcome, card"
        helper.createDatabase(TestDb, 146).apply {
            execSQL("$insert) VALUES ('${UUID.randomUUID()}', 'com.example.bank', 1, 7, 'Added', '1501')")
            close()
        }

        val newDb = helper.runMigrationsAndValidate(TestDb, 147, true)

        newDb.execSQL(
            "$insert, isCredit, accountId, creditCardId) VALUES ('${UUID.randomUUID()}', 'com.example.bank', 2, 8, " +
                "'Added', '1501', 1, 'account', 'card')"
        )
        newDb.query("SELECT card, isCredit, accountId, creditCardId FROM payment_notifications ORDER BY postTime").use {
            it.moveToFirst()
            it.getString(0) shouldBe "1501"
            (1..3).all(it::isNull) shouldBe true
            it.moveToNext()
            it.getInt(1) shouldBe 1
            it.getString(2) shouldBe "account"
            it.getString(3) shouldBe "card"
        }
        newDb.close()
    }

    @Test
    fun migrate144to145_ThePlansHavePlannedUpToTheLatestOfTheirPayments() {
        val rent = UUID.randomUUID().toString()
        val passport = UUID.randomUUID().toString()
        val new = UUID.randomUUID().toString()
        helper.createDatabase(TestDb, 144).apply {
            // Every month, once, and one without a payment.
            listOf(rent to 0, passport to 1, new to 0).forEach { (id, oneTime) ->
                execSQL(
                    """
                    INSERT INTO planned_payment_rules (startDate, intervalN, intervalType, oneTime, type,
                        accountId, amount, automatic, isSynced, isDeleted, id)
                    VALUES (1000, 1, 'MONTH', ?, 'EXPENSE', 'account', 800.0, 0, 0, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any>(oneTime, id)
                )
            }
            // The rent: paid early for 3000, and due on 2000. The passport: due on 5000.
            listOf(
                arrayOf<Any?>(1500L, null, 3000L, rent),
                arrayOf<Any?>(null, 2000L, null, rent),
                arrayOf<Any?>(null, 5000L, null, passport),
            ).forEach { payment ->
                execSQL(
                    """
                    INSERT INTO transactions (dateTime, dueDate, paidForDateTime, recurringRuleId, accountId,
                        type, amount, chargeShift, leftOut, isSynced, isDeleted, id)
                    VALUES (?, ?, ?, ?, 'account', 'EXPENSE', 800.0, 0, 0, 0, 0, lower(hex(randomblob(16))))
                    """.trimIndent(),
                    payment
                )
            }
            close()
        }

        val newDb = helper.runMigrationsAndValidate(TestDb, 145, true)

        fun plannedUntil(rule: String): Long? =
            newDb.query("SELECT plannedUntil FROM planned_payment_rules WHERE id = ?", arrayOf(rule)).use {
                it.moveToFirst()
                if (it.isNull(0)) null else it.getLong(0)
            }
        plannedUntil(rent) shouldBe 3000L
        plannedUntil(passport) shouldBe null
        plannedUntil(new) shouldBe null
        newDb.close()
    }

    @Test
    fun migrate143to144_LeftOutOfTheStatistics() {
        val transaction = UUID.randomUUID().toString()
        helper.createDatabase(TestDb, 143).apply {
            execSQL(
                """
                INSERT INTO transactions (accountId, type, amount, dateTime, chargeShift, isSynced, isDeleted, id)
                VALUES (?, 'EXPENSE', 10000.0, 1763632800000, 0, 0, 0, ?)
                """.trimIndent(),
                arrayOf<Any>(UUID.randomUUID().toString(), transaction)
            )
            close()
        }

        // A new column: a transaction from before counts in the statistics.
        val newDb = helper.runMigrationsAndValidate(TestDb, 144, true)

        newDb.query("SELECT leftOut FROM transactions WHERE id = ?", arrayOf(transaction)).use {
            it.moveToFirst()
            it.getInt(0) shouldBe 0
        }
        newDb.close()
    }

    @Test
    fun migrate141to142_Simulations() {
        helper.createDatabase(TestDb, 141).close()

        // Two new tables: Room adds them, and checks the schema.
        val newDb = helper.runMigrationsAndValidate(TestDb, 142, true)

        val simulation = UUID.randomUUID()
        newDb.execSQL(
            "INSERT INTO simulations (name, currency, orderNum, id) VALUES ('First car', 'EUR', 0.0, '$simulation')"
        )
        newDb.execSQL(
            "INSERT INTO simulation_items (simulationId, title, enabled, kind, month, amount, income, orderNum, " +
                "id) VALUES ('$simulation', 'Winter tyres', 1, 'once', '2027-11', 420.0, 0, 0.0, " +
                "'${UUID.randomUUID()}')"
        )
        newDb.query("SELECT everyMonths, price FROM simulation_items").use {
            it.moveToFirst()
            it.isNull(0) shouldBe true
            it.isNull(1) shouldBe true
        }
        newDb.close()
    }

    @Test
    fun migrate140to141_PaymentNotificationTablesGo() {
        helper.createDatabase(TestDb, 140).apply {
            execSQL(
                "INSERT INTO payment_sources (kind, id, name, accountId, creditCardId) " +
                    "VALUES ('app', 'test.bank', 'Bank', '${UUID.randomUUID()}', NULL)"
            )
            execSQL(
                "INSERT INTO payment_notifications (id, packageName, notificationKey, postTime, title, " +
                    "text, outcome, guessedAccount, reviewed) VALUES ('${UUID.randomUUID()}', " +
                    "'test.bank', 'key', 0, 'Bank', 'Hai pagato 10 €', 'Added', 0, 0)"
            )
            close()
        }

        // The two tables go, with the notifications' text they kept, and Room checks that nothing
        // else changed.
        val newDb = helper.runMigrationsAndValidate(TestDb, 141, true)

        newDb.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' " +
                "AND name IN ('payment_notifications', 'payment_sources')"
        ).use {
            it.moveToFirst()
            it.getInt(0) shouldBe 0
        }
        newDb.close()
    }

    @Test
    fun migrate138to139_QuickAdds() {
        helper.createDatabase(TestDb, 138).close()

        // A new table: Room adds it, and checks the schema.
        val newDb = helper.runMigrationsAndValidate(TestDb, 139, true)

        newDb.execSQL(
            "INSERT INTO quick_adds (type, accountId, amount, orderNum, id) " +
                "VALUES ('EXPENSE', '${UUID.randomUUID()}', NULL, 0.0, '${UUID.randomUUID()}')"
        )
        newDb.query("SELECT amount FROM quick_adds").use {
            it.moveToFirst()
            it.isNull(0) shouldBe true
        }
        newDb.close()
    }

    @Test
    fun migrate137to138_PlannedTransfersAndEndDates() {
        val rule = UUID.randomUUID().toString()
        helper.createDatabase(TestDb, 137).apply {
            execSQL(
                """
                INSERT INTO planned_payment_rules (startDate, intervalN, intervalType, oneTime, type,
                accountId, amount, isSynced, isDeleted, id)
                VALUES (1761933600000, 1, 'MONTH', 0, 'EXPENSE', ?, 800.0, 0, 0, ?)
                """.trimIndent(),
                arrayOf<Any>(UUID.randomUUID().toString(), rule)
            )
            close()
        }

        // Two new columns: a plan from before goes to no account and doesn't end.
        val newDb = helper.runMigrationsAndValidate(TestDb, 138, true)

        newDb.query("SELECT toAccountId, endDate FROM planned_payment_rules WHERE id = ?", arrayOf(rule)).use {
            it.moveToFirst()
            it.isNull(0) shouldBe true
            it.isNull(1) shouldBe true
        }
        newDb.close()
    }

    @Test
    fun migrate136to137_AccountValues() {
        helper.createDatabase(TestDb, 136).close()

        // A new table: Room adds it, and checks the schema.
        val newDb = helper.runMigrationsAndValidate(TestDb, 137, true)

        newDb.execSQL(
            "INSERT INTO account_values (accountId, time, value, id) " +
                "VALUES ('${UUID.randomUUID()}', 1761933600000, 8940.0, '${UUID.randomUUID()}')"
        )
        newDb.query("SELECT value FROM account_values").use {
            it.moveToFirst()
            it.getDouble(0) shouldBe 8940.0
        }
        newDb.close()
    }

    @Test
    fun migrate135to136_CreditCards() {
        val card = UUID.randomUUID().toString()
        val bank = UUID.randomUUID().toString()
        helper.createDatabase(TestDb, 135).apply {
            execSQL(
                """
                INSERT INTO accounts (name, color, orderNum, includeInBalance, type, archived,
                creditLimit, chargeDay, statementClosingDay, isSynced, isDeleted, id)
                VALUES ('Visa', 0, 0.0, 1, 'CREDIT_CARD', 0, 1500.0, 15, 25, 0, 0, ?)
                """.trimIndent(),
                arrayOf<Any>(card)
            )
            execSQL(
                """
                INSERT INTO accounts (name, color, orderNum, includeInBalance, type, archived,
                isSynced, isDeleted, id)
                VALUES ('Bank', 0, 1.0, 1, 'BANK', 0, 0, 0, ?)
                """.trimIndent(),
                arrayOf<Any>(bank)
            )
            listOf(
                Triple("Card expense", card, "EXPENSE"),
                Triple("Card refund", card, "INCOME"),
                Triple("Bank expense", bank, "EXPENSE"),
            ).forEach { (title, account, type) ->
                execSQL(
                    """
                    INSERT INTO transactions (accountId, type, amount, title, isSynced, isDeleted, id)
                    VALUES (?, ?, 10.0, ?, 0, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any>(account, type, title, UUID.randomUUID().toString())
                )
            }
            execSQL(
                """
                INSERT INTO planned_payment_rules (oneTime, type, accountId, amount, isSynced, isDeleted, id)
                VALUES (1, 'EXPENSE', ?, 12.0, 0, 0, ?)
                """.trimIndent(),
                arrayOf<Any>(card, UUID.randomUUID().toString())
            )
            close()
        }

        // The accounts table is checked too: it no longer has the card columns.
        val newDb = helper.runMigrationsAndValidate(
            TestDb,
            136,
            true,
            Migration135to136_CreditCards()
        )

        // The card account's settings are its card, under its id.
        newDb.query(
            "SELECT accountId, name, chargeDay, statementClosingDay, creditLimit, id FROM credit_cards"
        ).use {
            it.count shouldBe 1
            it.moveToFirst()
            it.getString(0) shouldBe card
            it.getString(1) shouldBe "Visa"
            it.getInt(2) shouldBe 15
            it.getInt(3) shouldBe 25
            it.getDouble(4) shouldBe 1500.0
            it.getString(5) shouldBe card
        }
        // Its expenses and planned expenses are paid with it; nothing else is.
        newDb.query("SELECT title, creditCardId FROM transactions").use {
            buildMap { while (it.moveToNext()) put(it.getString(0), it.getString(1)) } shouldBe
                mapOf("Card expense" to card, "Card refund" to null, "Bank expense" to null)
        }
        newDb.query("SELECT creditCardId FROM planned_payment_rules").use {
            it.moveToFirst()
            it.getString(0) shouldBe card
        }
        newDb.query("SELECT name FROM accounts ORDER BY orderNum").use {
            buildList { while (it.moveToNext()) add(it.getString(0)) } shouldBe listOf("Visa", "Bank")
        }
        newDb.close()
    }

    @Test
    fun migrate131to132_DeleteSoftDeleted() {
        val accountId = UUID.randomUUID().toString()
        helper.createDatabase(TestDb, 131).apply {
            listOf("Kept" to 0, "Deleted" to 1).forEach { (title, isDeleted) ->
                execSQL(
                    """
                    INSERT INTO planned_payment_rules
                    (oneTime, type, accountId, amount, title, isSynced, isDeleted, id)
                    VALUES (1, 'EXPENSE', ?, 10.0, ?, 0, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(accountId, title, isDeleted, UUID.randomUUID().toString())
                )
                execSQL(
                    """
                    INSERT INTO categories (name, color, orderNum, isSynced, isDeleted, id)
                    VALUES (?, 0, 0.0, 0, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(title, isDeleted, UUID.randomUUID().toString())
                )
            }
            close()
        }

        val newDb = helper.runMigrationsAndValidate(
            TestDb,
            132,
            true,
            Migration131to132_DeleteSoftDeleted()
        )

        newDb.query("SELECT title FROM planned_payment_rules").use {
            it.count shouldBe 1
            it.moveToFirst()
            it.getString(0) shouldBe "Kept"
        }
        newDb.query("SELECT name FROM categories").use {
            it.count shouldBe 1
            it.moveToFirst()
            it.getString(0) shouldBe "Kept"
        }
        newDb.close()
    }

    @Test
    fun migrate130to131_DropUsers() {
        helper.createDatabase(TestDb, 130).close()

        // The settings table stays in the file until LegacySettingsMigration copies it into
        // DataStore, so tables the schema dropped aren't checked.
        val newDb = helper.runMigrationsAndValidate(
            TestDb,
            131,
            false,
            Migration130to131_DropUsers()
        )

        newDb.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'users'").use {
            it.count shouldBe 0
        }
        newDb.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'settings'").use {
            it.count shouldBe 1
        }
        newDb.close()
    }

    @Test
    fun migrateAll() {
        // given:
        // Create the oldest version the migrations start from (docs/database.md).
        helper.createDatabase(TestDb, 130).apply {
            close()
        }

        // then:
        // Open latest version of the database.
        // Room validates and executes all migrations.
        Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            NivyRoomDatabase::class.java,
            TestDb
        ).addMigrations(*NivyRoomDatabase.migrations()).build().apply {
            openHelper.writableDatabase.close()
        }
    }

    companion object {
        private const val TestDb = "migration-test"
    }
}
