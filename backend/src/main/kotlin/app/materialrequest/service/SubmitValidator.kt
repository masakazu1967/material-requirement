package app.materialrequest.service

import app.materialrequest.domain.FieldError
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

data class SubmitLineInput(val itemId: String?, val quantity: BigDecimal?)

data class SubmitInput(
    val constructionNumber: String?,
    val desiredDeliveryDate: String?,
    val workflowId: String?,
    val lines: List<SubmitLineInput>?,
)

/** 入力の検査を済ませた提出の内容。 */
data class ValidSubmit(
    val constructionNumber: String,
    val desiredDeliveryDate: LocalDate,
    val workflowId: String,
    val lines: List<ValidLine>,
)

data class ValidLine(val itemId: UUID, val quantity: BigDecimal)

/** 入力の検査（BR1.1〜BR1.4、BR2.1 の選択の有無）。誤りは、項目ごとにまとめて返す。 */
object SubmitValidator {
    const val MAX_LINES = 100
    const val MAX_CONSTRUCTION_NUMBER = 10
    val MIN_QUANTITY: BigDecimal = BigDecimal("0.01")
    val MAX_QUANTITY: BigDecimal = BigDecimal("99999.99")

    fun validate(input: SubmitInput): Pair<ValidSubmit?, List<FieldError>> {
        val errors = mutableListOf<FieldError>()

        val construction = input.constructionNumber?.trim().orEmpty()
        if (construction.isEmpty() || construction.length > MAX_CONSTRUCTION_NUMBER) {
            errors += FieldError("constructionNumber", "工事番号は 1〜10 文字で入力してください。", "Enter a construction number of 1 to 10 characters.")
        }

        val date =
            try {
                input.desiredDeliveryDate?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.trim()) }
            } catch (e: DateTimeParseException) {
                null
            }
        if (date == null) {
            errors += FieldError("desiredDeliveryDate", "希望納期を日付で入力してください。", "Enter the desired delivery date as a date.")
        }

        val workflowId = input.workflowId?.trim().orEmpty()
        if (workflowId.isEmpty()) {
            errors += FieldError("workflowId", "承認ワークフローを選んでください。", "Select an approval workflow.")
        }

        val rawLines = input.lines.orEmpty()
        if (rawLines.isEmpty()) {
            errors += FieldError("lines", "物品を 1 行以上追加してください。", "Add at least one item line.")
        } else if (rawLines.size > MAX_LINES) {
            errors += FieldError("lines", "明細は 100 行までです。", "A request can have at most 100 lines.")
        }

        val lines = mutableListOf<ValidLine>()
        rawLines.take(MAX_LINES).forEachIndexed { index, line ->
            val itemId = line.itemId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            if (itemId == null) {
                errors += FieldError("lines[$index].itemId", "物品を選んでください。", "Select an item.")
            }
            val quantity = line.quantity
            if (quantity == null || !isValidQuantity(quantity)) {
                errors +=
                    FieldError(
                        "lines[$index].quantity",
                        "数量は 0.01〜99999.99（小数点以下 2 桁まで）で入力してください。",
                        "Enter a quantity from 0.01 to 99999.99 with at most 2 decimal places.",
                    )
            }
            if (itemId != null && quantity != null && isValidQuantity(quantity)) lines += ValidLine(itemId, quantity.setScale(2))
        }

        if (errors.isNotEmpty() || date == null) return null to errors
        return ValidSubmit(construction, date, workflowId, lines) to errors
    }

    fun isValidQuantity(quantity: BigDecimal): Boolean =
        quantity >= MIN_QUANTITY && quantity <= MAX_QUANTITY && quantity.stripTrailingZeros().scale() <= 2
}
