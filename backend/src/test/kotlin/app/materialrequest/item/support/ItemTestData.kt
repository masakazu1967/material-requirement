package app.materialrequest.item.support

import app.materialrequest.domain.Actor
import app.materialrequest.domain.Employee
import app.materialrequest.item.service.Fold
import app.materialrequest.support.Personas
import org.springframework.jdbc.core.JdbcTemplate

/** U2 の試験の補助。U1 の固定の物品（V2）を、試験のあとで元に戻すためのものなど。 */
object ItemTestData {
    /** V2 の固定の物品（U1 の試験とデモが使う）。 */
    val FIXED_ITEMS =
        listOf(
            Fixed("00000000-0000-4000-8000-000000000001", "ボルト M8", "金具", "個"),
            Fixed("00000000-0000-4000-8000-000000000002", "ナット M8", "金具", "個"),
            Fixed("00000000-0000-4000-8000-000000000003", "電線 VVF 2.0", "電材", "m"),
            Fixed("00000000-0000-4000-8000-000000000004", "保護メガネ", "安全用品", "個"),
            Fixed("00000000-0000-4000-8000-000000000005", "保護メガネ", "安全用品", "個"),
        )

    data class Fixed(val itemId: String, val name: String, val category: String, val unit: String)

    fun applicantActor(): Actor {
        val p = Personas.applicant
        return Actor(p.employeeId, Employee(p.employeeId, p.name, p.departmentId))
    }

    /** 物品の表と反映待ちを空にする。 */
    fun clear(jdbc: JdbcTemplate) {
        jdbc.execute("DELETE FROM items")
        jdbc.execute("TRUNCATE item_index_pending")
    }

    /** U1 の固定の物品を、畳んだ形を付けて入れ直す（U1 の試験が、物品の表に頼るため）。 */
    fun reseedFixed(jdbc: JdbcTemplate) {
        clear(jdbc)
        FIXED_ITEMS.forEach {
            jdbc.update(
                """
                INSERT INTO items (item_id, name, name_key, category, category_key, unit, created_at, created_by, updated_by)
                VALUES (?::uuid, ?, ?, ?, ?, ?, now(), 'system', 'system')
                """.trimIndent(),
                it.itemId,
                it.name,
                Fold.fold(it.name),
                it.category,
                Fold.fold(it.category),
                it.unit,
            )
        }
    }
}
