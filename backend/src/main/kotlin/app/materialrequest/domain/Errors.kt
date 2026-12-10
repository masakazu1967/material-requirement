package app.materialrequest.domain

/** 項目ごとの誤り。messages は日本語と英語で持つ。 */
data class FieldError(val field: String, val ja: String, val en: String)

data class ConflictInfo(
    val currentStatus: String,
    /** 状態を最後に変えた人の識別子。氏名は、応答を組み立てるときに人事の情報から読む。 */
    val changedById: String?,
)

/** problem+json で返す誤り。契約 C1 のエラーの扱いに従う。 */
open class ApiException(
    val status: Int,
    val type: String,
    val titleJa: String,
    val titleEn: String,
    val errors: List<FieldError> = emptyList(),
    val conflict: ConflictInfo? = null,
    val retryAfterSeconds: Int? = null,
    /** problem+json に足す追加の項目（例: 重なった物品の一覧 duplicates）。契約の追加は、項目の追加だけ。 */
    val extras: Map<String, Any> = emptyMap(),
) : RuntimeException("$type: $titleEn")

object ApiErrors {
    fun unauthenticated() =
        ApiException(401, "unauthenticated", "ログインが必要です。", "Sign-in is required.")

    fun forbidden() =
        ApiException(403, "forbidden", "この操作の権限がありません。", "You do not have permission.")

    fun notAnEmployee() =
        ApiException(403, "not-an-employee", "利用できません。", "You are not allowed to use this service.")

    fun validation(errors: List<FieldError>) =
        ApiException(400, "validation", "入力に誤りがあります。", "The input is invalid.", errors)

    fun notFound() =
        ApiException(404, "not-found", "見つかりません。", "Not found.")

    fun workflowNotFound() =
        ApiException(404, "workflow-not-found", "承認ワークフローが見つかりません。", "The approval workflow was not found.")

    fun workflowStopped() =
        ApiException(
            409,
            "workflow-stopped",
            "受け付けを止めています。別のワークフローを選ぶか、管理者に連絡してください。",
            "This workflow is not accepting requests. Choose another workflow or contact an administrator.",
        )

    fun conflict(info: ConflictInfo) =
        ApiException(409, "conflict", "この申請は、すでに状態が変わっています。", "The request has already changed state.", conflict = info)

    fun staleVersion() =
        ApiException(412, "stale-version", "申請が更新されています。読み直して、もう一度操作してください。", "The request was updated. Reload and try again.")

    fun requestInProgress() =
        ApiException(409, "request-in-progress", "処理中です。", "The request is being processed.", retryAfterSeconds = 1)

    fun upstreamUnavailable() =
        ApiException(
            503,
            "upstream-unavailable",
            "しばらくしてからもう一度お試しください。",
            "Please try again in a moment.",
        )
}

/** 人事の情報に従業員がいない。 */
class EmployeeNotFoundException(employeeId: String) : RuntimeException("従業員が見つかりません: $employeeId")

/** 人事の情報が読めない（時間切れ、失敗、遮断）。 */
class UpstreamUnavailableException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
