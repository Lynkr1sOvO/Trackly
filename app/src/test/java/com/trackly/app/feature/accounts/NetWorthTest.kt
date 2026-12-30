package com.trackly.app.feature.accounts

import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.model.AccountWithBalance
import com.trackly.app.core.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Test

class NetWorthTest {

    private fun account(id: Long, balance: Long, include: Boolean = true, archived: Boolean = false) =
        AccountWithBalance(
            account = AccountEntity(
                id = id,
                name = "A$id",
                type = AccountType.CASH,
                iconKey = "cash",
                colorKey = "green",
                includeInNetWorth = include,
                isArchived = archived,
                createdAt = 0,
            ),
            balance = balance,
        )

    @Test
    fun positiveBalancesAreAssetsNegativeAreLiabilities() {
        val netWorth = NetWorth.of(
            listOf(
                account(1, 100_000),
                account(2, -30_000),
                account(3, 50_000, include = false),
                account(4, 999_999, archived = true),
            ),
        )
        assertEquals(100_000L, netWorth.assets)
        assertEquals(30_000L, netWorth.liabilities)
        assertEquals(70_000L, netWorth.total)
    }

    @Test
    fun balanceInputTextDropsTrailingZeros() {
        assertEquals("", toInputText(0))
        assertEquals("2655", toInputText(265_500))
        assertEquals("-12.5", toInputText(-1_250))
        assertEquals("0.05", toInputText(5))
    }
}
