package com.trackly.app.feature.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.trackly.app.core.database.TracklyDatabase
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 完整备份与恢复。
 * - 导出时在一个数据库事务里读取所有表，保证快照一致；
 * - 恢复前先校验（格式、版本、引用完整性），再把当前数据另存一份安全备份，
 *   最后在一个事务里替换全部数据：要么全部成功，要么什么都不改。
 */
class BackupManager(
    private val context: Context,
    private val db: TracklyDatabase,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createBackup(): BackupFile = db.withTransaction {
        BackupFile(
            exportedAt = clock(),
            appVersion = appVersion,
            accounts = db.accountDao().getAll().map { it.toDto() },
            categories = db.categoryDao().getAll().map { it.toDto() },
            transactions = db.transactionDao().getAll().map { it.toDto() },
            budgets = db.budgetDao().getAll().map { it.toDto() },
            merchantRules = db.ruleDao().allMerchantRules().map { it.toDto() },
            paymentMethodRules = db.ruleDao().allMethodRules().map { it.toDto() },
        )
    }

    fun encode(backup: BackupFile): String = json.encodeToString(BackupFile.serializer(), backup)

    /** 解析并校验备份文本；不是合法的 Trackly 备份时抛出 [InvalidBackupException]。 */
    fun decode(text: String): BackupFile {
        val backup = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw InvalidBackupException(e.message ?: "malformed backup")
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException(e.message ?: "malformed backup")
        }
        validate(backup)
        return backup
    }

    suspend fun exportTo(uri: Uri) {
        val text = encode(createBackup())
        withContext(Dispatchers.IO) {
            val stream = requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "cannot open $uri" }
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    suspend fun readFrom(uri: Uri): BackupFile = withContext(Dispatchers.IO) {
        val stream = requireNotNull(context.contentResolver.openInputStream(uri)) { "cannot open $uri" }
        val bytes = stream.use { it.readBytes() }
        if (bytes.size > MAX_BACKUP_BYTES) throw InvalidBackupException("file too large")
        decode(bytes.toString(Charsets.UTF_8).removePrefix(UTF8_BOM))
    }

    suspend fun restore(backup: BackupFile) {
        validate(backup)
        saveSafetyCopy()
        val accounts = backup.accounts.map { it.toEntity() }
        val categories = backup.categories.map { it.toEntity() }.sortedBy { if (it.parentId == null) 0 else 1 }
        val transactions = backup.transactions.map { it.toEntity() }
        val budgets = backup.budgets.map { it.toEntity() }
        val merchantRules = backup.merchantRules.map { it.toEntity() }
        val methodRules = backup.paymentMethodRules.map { it.toEntity() }
        db.withTransaction {
            db.transactionDao().deleteAll()
            db.budgetDao().deleteAll()
            db.categoryDao().deleteAll()
            db.accountDao().deleteAll()
            db.accountDao().insertAll(accounts)
            db.categoryDao().insertAll(categories)
            db.transactionDao().insertAll(transactions)
            db.budgetDao().insertAll(budgets)
            // 规则随分类、账户的删除已级联清空，这里再明确清一次
            db.ruleDao().clearMerchantRules()
            db.ruleDao().clearMethodRules()
            db.ruleDao().insertMerchantRules(merchantRules)
            db.ruleDao().insertMethodRules(methodRules)
        }
    }

    /** 恢复前把当前数据存到应用私有目录，只保留最近 [KEEP_SAFETY_COPIES] 份。 */
    private suspend fun saveSafetyCopy() {
        val text = encode(createBackup())
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, SAFETY_DIR).apply { mkdirs() }
            File(dir, "pre-restore-${clock()}.json").writeText(text, Charsets.UTF_8)
            dir.listFiles { file -> file.name.startsWith("pre-restore-") }
                ?.sortedByDescending { it.name.removePrefix("pre-restore-").removeSuffix(".json").toLongOrNull() ?: 0L }
                ?.drop(KEEP_SAFETY_COPIES)
                ?.forEach { it.delete() }
        }
    }

    fun safetyCopies(): List<File> =
        File(context.filesDir, SAFETY_DIR).listFiles()?.filter { it.name.startsWith("pre-restore-") }.orEmpty()

    private fun validate(backup: BackupFile) {
        if (backup.format != BackupFile.FORMAT) throw InvalidBackupException("not a Trackly backup")
        if (backup.version > BackupFile.VERSION) throw InvalidBackupException("backup is from a newer version")
        val accountIds = backup.accounts.map { it.id }.toSet()
        val categoryIds = backup.categories.map { it.id }.toSet()
        if (accountIds.size != backup.accounts.size || categoryIds.size != backup.categories.size) {
            throw InvalidBackupException("duplicate ids")
        }
        // 触发枚举校验
        backup.accounts.forEach { it.toEntity() }
        backup.categories.forEach { it.toEntity() }
        val categoriesById = backup.categories.associateBy { it.id }
        fun isTopLevel(id: Long?) = id != null && categoriesById[id]?.let { it.parentId == null } == true
        // 子分类只有一层，并且和父分类同类型
        backup.categories.forEach { category ->
            val parentId = category.parentId ?: return@forEach
            if (!isTopLevel(parentId) || categoriesById.getValue(parentId).type != category.type) {
                throw InvalidBackupException("category ${category.id} has invalid parent")
            }
        }
        backup.transactions.forEach { record ->
            val type = record.toEntity().type
            if (record.amount <= 0) throw InvalidBackupException("record ${record.id} has invalid amount")
            if (record.accountId !in accountIds) throw InvalidBackupException("record ${record.id} has unknown account")
            if (type == TransactionType.TRANSFER) {
                if (record.toAccountId == null || record.toAccountId !in accountIds) {
                    throw InvalidBackupException("transfer ${record.id} has unknown destination")
                }
            } else if (!isTopLevel(record.categoryId)) {
                throw InvalidBackupException("record ${record.id} has unknown category")
            }
            val subcategoryId = record.subcategoryId
            if (subcategoryId != null &&
                (type == TransactionType.TRANSFER || categoriesById[subcategoryId]?.parentId != record.categoryId)
            ) {
                throw InvalidBackupException("record ${record.id} has invalid subcategory")
            }
        }
        backup.budgets.forEach { budget ->
            if (budget.amount <= 0) throw InvalidBackupException("budget ${budget.id} has invalid amount")
            if (budget.categoryId != null && !isTopLevel(budget.categoryId)) {
                throw InvalidBackupException("budget ${budget.id} has unknown category")
            }
        }
        if (backup.merchantRules.distinctBy { it.merchant }.size != backup.merchantRules.size ||
            backup.paymentMethodRules.distinctBy { it.app to it.method }.size != backup.paymentMethodRules.size
        ) {
            throw InvalidBackupException("duplicate rules")
        }
        backup.merchantRules.forEach { rule ->
            val subcategoryId = rule.subcategoryId
            if (!isTopLevel(rule.categoryId) ||
                (subcategoryId != null && categoriesById[subcategoryId]?.parentId != rule.categoryId)
            ) {
                throw InvalidBackupException("merchant rule ${rule.merchant} has unknown category")
            }
        }
        backup.paymentMethodRules.forEach { rule ->
            rule.toEntity() // 触发枚举校验
            if (rule.accountId !in accountIds) throw InvalidBackupException("payment method rule has unknown account")
        }
    }

    companion object {
        const val SAFETY_DIR = "backups"
        const val KEEP_SAFETY_COPIES = 3
        private const val MAX_BACKUP_BYTES = 64L * 1024 * 1024
    }
}
