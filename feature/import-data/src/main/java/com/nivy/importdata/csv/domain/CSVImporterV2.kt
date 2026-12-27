package com.nivy.importdata.csv.domain

import com.nivy.base.model.AccountType
import androidx.compose.ui.graphics.toArgb
import arrow.core.Either
import arrow.core.flatMap
import arrow.core.raise.Raise
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
import com.nivy.data.backup.CSVRow
import com.nivy.data.backup.ImportResult
import com.nivy.data.backup.RowProblem
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.design.system.colors.NIVY_COLOR_PICKER_HUES
import com.nivy.domain.usecase.csv.NivyCsvRow
import com.nivy.importdata.csv.ColumnMapping
import com.nivy.importdata.csv.ImportantFields
import com.nivy.importdata.csv.OptionalFields
import com.nivy.importdata.csv.TransferFields
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.pure.util.nextOrderNum
import com.nivy.design.system.colors.Palette
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import java.util.UUID
import javax.inject.Inject
import com.nivy.importdata.csv.CSVRow as CSVRowNew

// Reading the rows takes the first half of the import's progress, saving them the rest.
private const val SavingStartsAt = 0.5

class CSVImporterV2 @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val transactionMapper: TransactionMapper,
    private val categoryRepository: CategoryRepository,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val timeConverter: TimeConverter,
    private val transaction: DatabaseTransaction,
) {

    lateinit var accounts: List<Account>
    lateinit var categories: List<Category>

    private var newCategoryColorIndex = 0
    private var newAccountColorIndex = 0

    // As ImportResult has it.
    private val currencyStated = mutableMapOf<AccountId, Boolean>()

    /**
     * Imports the rows of [csv] after its header, all of it or nothing: the accounts and
     * categories made for the rows are written in the same database transaction, so that an
     * import cut short leaves the wallet as it was.
     */
    suspend fun import(
        csv: List<CSVRowNew>,
        importantFields: ImportantFields,
        transferFields: TransferFields,
        optionalFields: OptionalFields,
        onProgress: suspend (progressPercent: Double) -> Unit,
    ): ImportResult = transaction.run {
        val rows = csv.withTransferAmounts(importantFields.amount).drop(1) // drop the header
        val rowsCount = rows.size

        newCategoryColorIndex = 0
        newAccountColorIndex = 0
        currencyStated.clear()

        accounts = accountRepository.findAll()
        val initialAccountsCount = accounts.size

        categories = categoryRepository.findAll()
        val initialCategoriesCount = categories.size

        val baseCurrency = currencyRepository.getBaseCurrency().code

        val failedRows = mutableListOf<CSVRow>()

        // Each amount column's decimal separator, from its amounts that can only be decimal.
        val decimals = AmountDecimals(
            amount = decimalSeparatorOf(rows.map { it.extractValue(importantFields.amount) }),
            toAmount = decimalSeparatorOf(rows.map { it.extractValue(transferFields.toAmount) }),
        )

        val transactions = rows.mapIndexedNotNull { index, row ->
            val progressPercent = if (rowsCount > 0) {
                index / rowsCount.toDouble()
            } else {
                0.0
            }
            onProgress(progressPercent / 2)

            mapToTransaction(
                baseCurrency = baseCurrency,
                decimals = decimals,
                importantFields = importantFields,
                transferFields = transferFields,
                optionalFields = optionalFields,
                row = row,
            ).flatMap { entity ->
                // What the mapper still refuses isn't added either.
                with(transactionMapper) { entity.toDomain() }.mapLeft { RowProblem.NotAdded }
            }.onLeft { problem ->
                failedRows.add(
                    CSVRow(
                        index = index + 2, // + 1 because we skip Header and +1 because they don't start from zero
                        content = row.values,
                        problem = problem,
                    )
                )
            }.getOrNull()
        }

        for ((index, transaction) in transactions.withIndex()) {
            val progressPercent = if (rowsCount > 0) {
                index / transactions.size.toDouble()
            } else {
                0.0
            }
            onProgress(SavingStartsAt + progressPercent * (1 - SavingStartsAt))
            transactionRepository.save(transaction)
        }

        ImportResult(
            rowsFound = rowsCount,
            transactionsImported = transactions.size,
            accountsImported = accounts.size - initialAccountsCount,
            categoriesImported = categories.size - initialCategoriesCount,
            failedRows = failedRows.toImmutableList(),
            currencyStated = currencyStated.toImmutableMap(),
        )
    }

    /**
     * In a file of Nivy's own, a transfer has 0.00 under its [amount] and what left the account in
     * [NivyCsvRow.TransferAmount]: here it's under its amount, as in other files.
     */
    private fun List<CSVRowNew>.withTransferAmounts(amount: ColumnMapping<Int>): List<CSVRowNew> {
        val transferAmount = firstOrNull()?.values.orEmpty().indexOf(NivyCsvRow.TransferAmount)
        if (transferAmount == -1) return this
        return map { row ->
            val left = row.values.getOrNull(transferAmount)
            if (left.isNullOrBlank() || parseAmount(row.extractValue(amount), metadata = 1) != 0.0) return@map row
            row.copy(values = row.values.mapIndexed { i, value -> if (i == amount.index) left else value })
        }
    }

    /**
     * The row as a transaction, or the first [RowProblem], in their order, that keeps it out. The row
     * is read and checked in full before an account or a category is made for it, so a row that's
     * refused leaves none behind.
     */
    private suspend fun mapToTransaction(
        baseCurrency: String,
        decimals: AmountDecimals,
        row: CSVRowNew,
        importantFields: ImportantFields,
        transferFields: TransferFields,
        optionalFields: OptionalFields,
    ): Either<RowProblem, TransactionEntity> = either {
        val type = ensureNotNull(
            parseTransactionType(
                value = row.extractValue(importantFields.type),
                metadata = importantFields.type.metadata,
            )
        ) { RowProblem.NoType }

        // A transfer's Amount is what leaves the account; To Amount, if any, is what arrives.
        val amount = ensureNotNull(
            parseAmount(
                value = row.extractValue(importantFields.amount),
                metadata = importantFields.amount.metadata,
                decimalSeparator = decimals.amount,
            )
        ) { RowProblem.NoAmount }
        // One too large to be a number is none.
        ensure(amount.isFinite()) { RowProblem.NoAmount }
        ensure(amount > 0) { RowProblem.ZeroAmount }

        val dateTime = ensureNotNull(
            parseDate(
                row.extractValue(importantFields.date),
                importantFields.date.metadata
            )
        ) { RowProblem.NoDate }

        val accountName = ensureNotNull(
            parseText(
                value = row.extractValue(importantFields.account),
                metadata = importantFields.account.metadata
            )
        ) { RowProblem.NoAccount }
        val accountCurrency = parseText(
            value = row.extractValue(importantFields.accountCurrency),
            metadata = importantFields.accountCurrency.metadata
        )
        val arrival = if (type == TransactionType.TRANSFER) {
            readArrival(accountName, accountCurrency, baseCurrency, decimals, row, transferFields)
        } else {
            null
        }

        val account = ensureNotNull(
            mapAccount(
                baseCurrency = baseCurrency,
                accountNameString = accountName,
                currencyRawString = accountCurrency,
            )
        ) { RowProblem.NotAdded }
        val toAccount = arrival?.let {
            ensureNotNull(
                mapAccount(
                    baseCurrency = baseCurrency,
                    accountNameString = it.accountName,
                    currencyRawString = it.accountCurrency,
                )
            ) { RowProblem.NotAdded }
        }

        val category = mapCategory(
            categoryNameString = parseText(
                value = row.extractValue(optionalFields.category),
                metadata = optionalFields.category.metadata
            ),
        )
        val title = parseText(
            row.extractValue(optionalFields.title),
            optionalFields.title.metadata
        )
        val description = parseText(
            row.extractValue(optionalFields.description),
            optionalFields.description.metadata
        )

        TransactionEntity(
            id = UUID.randomUUID(),
            type = type,
            amount = amount,
            accountId = account.id.value,
            toAccountId = toAccount?.id?.value,
            toAmount = arrival?.amount ?: amount,
            dateTime = with(timeConverter) { dateTime.toUTC() },
            dueDate = null,
            categoryId = category?.id?.value,
            title = title,
            description = description
        )
    }

    /** Where a transfer from [accountName] goes, and what arrives there, as its row says. */
    private fun Raise<RowProblem>.readArrival(
        accountName: String,
        accountCurrency: String?,
        baseCurrency: String,
        decimals: AmountDecimals,
        row: CSVRowNew,
        transferFields: TransferFields,
    ): Arrival {
        val toAccountName = ensureNotNull(
            parseText(
                value = row.extractValue(transferFields.toAccount),
                metadata = transferFields.toAccount.metadata
            )
        ) { RowProblem.NoToAccount }
        val toAccountCurrency = parseText(
            value = row.extractValue(transferFields.toAccountCurrency),
            metadata = transferFields.toAccountCurrency.metadata
        ) ?: accountCurrency
        // A transfer to the account it leaves isn't one.
        ensure(nameKey(toAccountName) != nameKey(accountName)) { RowProblem.SameAccount }

        val toAmount = parseAmount(
            value = row.extractValue(transferFields.toAmount),
            metadata = transferFields.toAmount.metadata,
            decimalSeparator = decimals.toAmount,
        )
        if (toAmount == null) {
            // Between two currencies, what arrives isn't what left: without a To Amount, the row is
            // skipped and listed rather than taken one for one.
            ensure(
                assetOf(accountName, accountCurrency, baseCurrency) ==
                    assetOf(toAccountName, toAccountCurrency, baseCurrency)
            ) { RowProblem.NoToAmount }
        } else {
            // Nothing arriving, or more than a number holds, is no amount.
            ensure(PositiveDouble.from(toAmount).isRight()) { RowProblem.NoToAmount }
        }
        return Arrival(toAccountName, toAccountCurrency, toAmount)
    }

    /** A transfer's other side: its account, and what arrives, null when it's what left. */
    private data class Arrival(val accountName: String, val accountCurrency: String?, val amount: Double?)

    /** The decimal separator of the Amount and To Amount columns, when their amounts tell. */
    private data class AmountDecimals(val amount: Char?, val toAmount: Char?)

    /** How an account's name is matched: whatever the case and the spaces around it. */
    private fun nameKey(name: String): String = name.trim().lowercase()

    /** The currency of the account named [name]: its own if it exists, else the one it'd be made in. */
    private fun assetOf(name: String, currencyRawString: String?, baseCurrency: String): AssetCode? =
        accounts.firstOrNull { nameKey(name) == nameKey(it.name.value) }?.asset
            ?: AssetCode.from(mapCurrency(baseCurrency = baseCurrency, currencyCode = currencyRawString)).getOrNull()

    // Each early return either finds the account or gives up on the row.
    @Suppress("ReturnCount")
    private suspend fun mapAccount(
        baseCurrency: String,
        accountNameString: String?,
        currencyRawString: String?,
    ): Account? {
        if (accountNameString == null || accountNameString.isBlank()) return null

        val existingAccount = accounts.firstOrNull { nameKey(accountNameString) == nameKey(it.name.value) }
        val stated = currencyRawString?.let(NivyCurrency::fromCode)?.code
        if (existingAccount != null) {
            if (stated == existingAccount.asset.code) currencyStated[existingAccount.id] = true
            return existingAccount
        }

        // create new account
        val colorArgb = when {
            accountNameString.lowercase().contains("cash") -> {
                Palette.Green
            }

            accountNameString.lowercase().contains("revolut") -> {
                Palette.NivyDark
            }

            else -> NIVY_COLOR_PICKER_HUES.getOrElse(newAccountColorIndex++) {
                newAccountColorIndex = 0
                NIVY_COLOR_PICKER_HUES.first()
            }
        }.toArgb()

        val newAccount = either {
            Account(
                id = AccountId(UUID.randomUUID()),
                name = NotBlankTrimmedString.from(accountNameString).bind(),
                asset = AssetCode.from(
                    mapCurrency(baseCurrency = baseCurrency, currencyCode = currencyRawString)
                ).bind(),
                color = ColorInt(colorArgb),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = accountRepository.findMaxOrderNum().nextOrderNum(),
            )
        }.getOrNull() ?: return null
        accountRepository.save(newAccount)
        accounts = accountRepository.findAll()
        currencyStated[newAccount.id] = stated != null

        return newAccount
    }

    private fun mapCurrency(
        baseCurrency: String,
        currencyCode: String?
    ): String {
        return if (currencyCode != null && currencyCode.isNotBlank()) {
            NivyCurrency.fromCode(currencyCode)?.code ?: baseCurrency
        } else {
            baseCurrency
        }
    }

    private suspend fun mapCategory(categoryNameString: String?): Category? {
        if (categoryNameString == null || categoryNameString.isBlank()) return null

        val existingCategory = categories.firstOrNull {
            categoryNameString.lowercase() == it.name.value.lowercase()
        }
        if (existingCategory != null) {
            return existingCategory
        }

        // create new category
        val colorArgb = NIVY_COLOR_PICKER_HUES.getOrElse(newCategoryColorIndex++) {
            newCategoryColorIndex = 0
            NIVY_COLOR_PICKER_HUES.first()
        }.toArgb()

        val newCategory: Category? = either {
            Category(
                id = CategoryId(UUID.randomUUID()),
                name = NotBlankTrimmedString.from(categoryNameString).bind(),
                color = ColorInt(colorArgb),
                icon = null,
                orderNum = categoryRepository.findMaxOrderNum().nextOrderNum(),
            )
        }.getOrNull()

        if (newCategory != null) {
            categoryRepository.save(newCategory)
            categories = categoryRepository.findAll()
        }

        return newCategory
    }
}
