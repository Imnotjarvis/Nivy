package com.nivy.wallet.migrations.impl

import com.nivy.data.db.dao.write.WriteCategoryDao
import com.nivy.wallet.migrations.Migration
import javax.inject.Inject

/**
 * Takes away, once, the category of what names one that isn't there, as an Ivy Wallet backup restored
 * before left it. Importing a backup does it for what it brings.
 */
class MissingCategoriesMigration @Inject constructor(
    private val writeCategoryDao: WriteCategoryDao,
) : Migration {
    override val key: String
        get() = "missing_categories"

    override suspend fun migrate() {
        writeCategoryDao.uncategorizeMissing()
    }
}
