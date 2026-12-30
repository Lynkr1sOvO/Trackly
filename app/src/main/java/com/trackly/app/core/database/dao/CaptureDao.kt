package com.trackly.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.database.entity.CapturedPaymentEntity
import com.trackly.app.core.database.entity.MerchantRuleEntity
import com.trackly.app.core.database.entity.PaymentMethodRuleEntity
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface CaptureDao {
    @Insert
    suspend fun insert(capture: CapturedPaymentEntity): Long

    @Update
    suspend fun update(capture: CapturedPaymentEntity)

    @Query("SELECT * FROM captured_payments WHERE id = :id")
    suspend fun getById(id: Long): CapturedPaymentEntity?

    @Query("SELECT * FROM captured_payments WHERE status = 'PENDING' ORDER BY occurredAt DESC, id DESC")
    fun observePending(): Flow<List<CapturedPaymentEntity>>

    /** 同收支、同金额、时间在 [from, to] 之间的识别记录（任何状态），用于去重。 */
    @Query(
        "SELECT * FROM captured_payments WHERE type = :type AND amount = :amount " +
            "AND occurredAt BETWEEN :from AND :to ORDER BY id",
    )
    suspend fun findSimilar(type: TransactionType, amount: Long, from: Long, to: Long): List<CapturedPaymentEntity>

    @Query("UPDATE captured_payments SET status = :status, transactionId = :transactionId WHERE id = :id")
    suspend fun setStatus(id: Long, status: CaptureStatus, transactionId: Long?)

    /** 清理早于 [before] 的已处理记录；待确认的一直保留。 */
    @Query("DELETE FROM captured_payments WHERE status != 'PENDING' AND capturedAt < :before")
    suspend fun purgeHandled(before: Long): Int
}

@Dao
interface RuleDao {
    @Upsert
    suspend fun upsertMerchantRule(rule: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rules WHERE merchant = :merchant")
    suspend fun merchantRule(merchant: String): MerchantRuleEntity?

    @Query("SELECT * FROM merchant_rules ORDER BY merchant")
    suspend fun allMerchantRules(): List<MerchantRuleEntity>

    @Query("SELECT COUNT(*) FROM merchant_rules")
    fun observeMerchantRuleCount(): Flow<Int>

    @Insert
    suspend fun insertMerchantRules(rules: List<MerchantRuleEntity>)

    @Query("DELETE FROM merchant_rules")
    suspend fun clearMerchantRules()

    @Upsert
    suspend fun upsertMethodRule(rule: PaymentMethodRuleEntity)

    @Query("SELECT * FROM payment_method_rules WHERE app = :app AND method = :method")
    suspend fun methodRule(app: PaymentApp, method: String): PaymentMethodRuleEntity?

    @Query("SELECT * FROM payment_method_rules ORDER BY app, method")
    suspend fun allMethodRules(): List<PaymentMethodRuleEntity>

    @Insert
    suspend fun insertMethodRules(rules: List<PaymentMethodRuleEntity>)

    @Query("DELETE FROM payment_method_rules")
    suspend fun clearMethodRules()
}
