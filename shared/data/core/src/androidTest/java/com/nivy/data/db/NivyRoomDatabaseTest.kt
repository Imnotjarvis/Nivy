package com.nivy.data.db

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NivyRoomDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun deleteDatabase() {
        context.deleteDatabase(NivyRoomDatabase.DB_NAME)
    }

    @Test
    fun aPhoneWithLittleMemoryCanReadWhileATransactionIsOpenToo() {
        // given: Room takes one that says nothing of its memory for one with little
        val phone = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == ACTIVITY_SERVICE) null else super.getSystemService(name)
        }

        // when
        val db = NivyRoomDatabase.create(phone)

        // then
        db.openHelper.writableDatabase.isWriteAheadLoggingEnabled shouldBe true
        db.close()
    }
}
