package com.trackly.app.feature.backup

import android.content.Context
import android.net.Uri
import com.trackly.app.R
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.toLocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** UTF-8 字节序标记（U+FEFF）。用码位构造，避免源码里出现不可见字符。 */
val UTF8_BOM: String = Char(0xFEFF).toString()

/** CSV 工具：RFC 4180 转义，并防止表格软件把文本当公式执行。 */
object Csv {
    private val formulaPrefixes = charArrayOf('=', '+', '-', '@', '\t', '\r')

    /**
     * @param guardFormula 文本字段（分类、备注等）以 = + - @ 开头时加一个单引号，
     *   避免 Excel 当作公式；数字字段（金额）不要开启。
     */
    fun escape(field: String, guardFormula: Boolean = true): String {
        val value = if (guardFormula && field.isNotEmpty() && field[0] in formulaPrefixes) "'$field" else field
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    fun row(fields: List<Pair<String, Boolean>>): String = fields.joinToString(",") { (value, guard) -> escape(value, guard) }
}

/**
 * 导出全部记录为 CSV。UTF-8 带 BOM、CRLF 换行，Excel 直接双击打开中文不乱码。
 * 金额列：支出为负、收入为正，转账为正数（另有“转入账户”列）。
 */
class CsvExporter(
    private val context: Context,
    private val transactionDao: TransactionDao,
) {
    suspend fun exportTo(uri: Uri) {
        val text = buildCsv(transactionDao.getAllDetails())
        withContext(Dispatchers.IO) {
            val stream = requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "cannot open $uri" }
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    fun buildCsv(records: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): String {
        val resources = context.resources
        val typeLabels = mapOf(
            TransactionType.EXPENSE to resources.getString(R.string.type_expense),
            TransactionType.INCOME to resources.getString(R.string.type_income),
            TransactionType.TRANSFER to resources.getString(R.string.type_transfer),
        )
        val dateFormat = DateTimeFormatter.ISO_LOCAL_DATE
        val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
        val builder = StringBuilder(UTF8_BOM)
        builder.append(resources.getString(R.string.csv_header)).append("\r\n")
        records.forEach { record ->
            val time = record.occurredAt.toLocalDateTime(zone)
            val signed = when (record.type) {
                TransactionType.EXPENSE -> -record.amount
                TransactionType.INCOME, TransactionType.TRANSFER -> record.amount
            }
            builder.append(
                Csv.row(
                    listOf(
                        time.format(dateFormat) to false,
                        time.format(timeFormat) to false,
                        typeLabels.getValue(record.type) to true,
                        MoneyFormatter.plain(signed) to false,
                        record.categoryName.orEmpty() to true,
                        record.subcategoryName.orEmpty() to true,
                        record.accountName to true,
                        record.toAccountName.orEmpty() to true,
                        record.note to true,
                    ),
                ),
            ).append("\r\n")
        }
        return builder.toString()
    }
}
