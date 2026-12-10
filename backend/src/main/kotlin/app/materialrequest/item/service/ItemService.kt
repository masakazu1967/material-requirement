package app.materialrequest.item.service

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.Actor
import app.materialrequest.domain.FieldError
import app.materialrequest.item.Item
import app.materialrequest.item.ItemErrors
import app.materialrequest.item.ItemInput
import app.materialrequest.item.ItemStatus
import app.materialrequest.item.ValidItemInput
import app.materialrequest.item.persistence.IndexPendingRepository
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.toView
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.util.UUID

/** 入力の選択肢（`GET /items/options`）。 */
data class ItemOptions(val categories: List<String>, val units: List<String>)

/**
 * 物品の登録、更新、取得、入力の選択肢（W2、W3）。
 * 登録と更新は、物品と反映待ちの記録を、同じ取引で保存する。検索のサービスは呼ばない（NFR 設計 PD5）。
 * 同時の更新の判定（版番号）と同名の確認は、データベースの値で行う（SD6）。
 */
class ItemService(
    private val items: ItemRepository,
    private val pending: IndexPendingRepository,
    private val tx: TransactionTemplate,
    private val settings: AppProperties.ItemSettings,
    private val clock: Clock,
) {
    private val optionsCache =
        Caffeine
            .newBuilder()
            .expireAfterWrite(settings.optionsCacheTtl)
            .maximumSize(1)
            .build<String, ItemOptions>()

    /** 登録する（BR10.1〜BR10.6）。同名で同じ種類があり、確認がないときは、409 duplicate-item。 */
    fun register(
        actor: Actor,
        input: ItemInput,
    ): Item {
        val valid = validate(input, forUpdate = false)
        val nameKey = Fold.fold(valid.name)
        val created =
            tx.execute {
                val categoryKey = Fold.fold(valid.category)
                // 同じ組の登録を順に並べ、二重の押下でも、2 つ目が同名の確認になるようにする（BR10.5）。
                items.lockNameAndCategory(nameKey, categoryKey)
                val category = items.findCategorySpelling(categoryKey) ?: valid.category
                if (!input.confirmDuplicate) {
                    val duplicates = items.findDuplicates(nameKey, categoryKey)
                    if (duplicates.isNotEmpty()) throw ItemErrors.duplicate(duplicates.map { it.toView() })
                }
                val item =
                    items.insert(UUID.randomUUID(), valid.name, nameKey, category, categoryKey, valid.unit, actor.employeeId, clock.instant())
                pending.add(item.itemId, item.version)
                item
            }!!
        optionsCache.invalidateAll()
        return created
    }

    /** 更新する（BR10.7）。判定の順は、入力、存在（404）、版番号（412）。同名の確認はしない。 */
    fun update(
        actor: Actor,
        itemId: UUID,
        expectedVersion: Int,
        input: ItemInput,
    ): Item {
        val valid = validate(input, forUpdate = true)
        val updated =
            tx.execute {
                val current = items.lockById(itemId) ?: throw ItemErrors.notFound()
                if (current.version != expectedVersion) throw ItemErrors.staleVersion()
                val nameKey = Fold.fold(valid.name)
                val categoryKey = Fold.fold(valid.category)
                val category = items.findCategorySpelling(categoryKey, excludeId = itemId) ?: valid.category
                // 状態を省略したときは、今の状態を保つ（使用停止の物品が、使用中に戻らない）。
                val status = valid.status ?: current.status
                val item = items.update(itemId, valid.name, nameKey, category, categoryKey, valid.unit, status, actor.employeeId, clock.instant())
                pending.add(item.itemId, item.version)
                item
            }!!
        optionsCache.invalidateAll()
        return updated
    }

    /** データベースの今の値を返す（更新の欄を開くとき）。 */
    fun get(itemId: UUID): Item = items.findById(itemId) ?: throw ItemErrors.notFound()

    /** 種類の一覧は、60 秒使い回す（PD6）。登録した画面は、自分の種類を、すぐ使える（このインスタンスでは、登録で捨てる）。 */
    fun options(): ItemOptions =
        optionsCache.get(OPTIONS_KEY) { ItemOptions(items.listCategories(), settings.units) }

    /** 入力の検査（BR10.2〜BR10.4、BR10.8）。誤りは項目ごとにまとめて返す（SD4）。 */
    fun validate(
        input: ItemInput,
        forUpdate: Boolean,
    ): ValidItemInput {
        val errors = mutableListOf<FieldError>()
        val name = input.name?.trim().orEmpty()
        if (name.isEmpty() || name.codePointCount(0, name.length) > MAX_NAME) {
            errors += FieldError("name", "物品名は、1〜200文字で入力してください。", "Enter an item name of 1 to 200 characters.")
        }
        val category = input.category?.trim().orEmpty()
        if (category.isEmpty() || category.codePointCount(0, category.length) > MAX_CATEGORY) {
            errors += FieldError("category", "種類は、1〜50文字で入力してください。", "Enter a category of 1 to 50 characters.")
        }
        val unit = input.unit?.trim().orEmpty()
        if (unit.isEmpty() || unit !in settings.units) {
            errors += FieldError("unit", "単位は、一覧から選んでください。", "Choose a unit from the list.")
        }
        var status: ItemStatus? = null
        if (input.status != null) {
            status = ItemStatus.fromValue(input.status)
            if (status == null) {
                errors += FieldError("status", "状態は、active か inactive にしてください。", "The status must be active or inactive.")
            }
        } else if (!forUpdate) {
            status = ItemStatus.ACTIVE
        }
        if (errors.isNotEmpty()) throw app.materialrequest.domain.ApiErrors.validation(errors)
        return ValidItemInput(name, category, unit, status)
    }

    private companion object {
        const val MAX_NAME = 200
        const val MAX_CATEGORY = 50
        const val OPTIONS_KEY = "options"
    }
}
