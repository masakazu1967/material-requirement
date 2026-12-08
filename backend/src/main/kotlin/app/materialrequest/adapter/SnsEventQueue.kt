package app.materialrequest.adapter

import app.materialrequest.domain.OutboxEventRecord
import app.materialrequest.port.EventQueuePort
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import software.amazon.awssdk.services.sns.SnsClient
import software.amazon.awssdk.services.sns.model.MessageAttributeValue
import software.amazon.awssdk.services.sns.model.PublishRequest

/** SNS の FIFO トピックへ発行する。順序のグループは申請の識別子、重複排除は eventId（SC5、契約 C3）。 */
class SnsEventQueue(
    private val client: SnsClient,
    private val topicArn: String,
) : EventQueuePort {
    private val mapper =
        ObjectMapper().registerModule(JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

    override fun publish(event: OutboxEventRecord) {
        client.publish(
            PublishRequest
                .builder()
                .topicArn(topicArn)
                .message(EventPayload.toJson(mapper, event))
                .messageGroupId(event.requestId.toString())
                .messageDeduplicationId(event.eventId.toString())
                .messageAttributes(
                    mapOf(
                        "kind" to
                            MessageAttributeValue
                                .builder()
                                .dataType("String")
                                .stringValue(event.kind.value)
                                .build(),
                    ),
                ).build(),
        )
    }
}

/** 出来事の本文。定めた項目だけを持つ。氏名、メールアドレス、理由などは含めない（BR8.1、契約 C3）。 */
object EventPayload {
    fun toJson(
        mapper: ObjectMapper,
        event: OutboxEventRecord,
    ): String =
        mapper.writeValueAsString(
            linkedMapOf(
                "eventId" to event.eventId.toString(),
                "sequence" to event.sequence,
                "kind" to event.kind.value,
                "requestId" to event.requestId.toString(),
                "submissionRound" to event.submissionRound,
                "actorId" to event.actorId,
                "recipientIds" to event.recipientIds,
                "occurredAt" to event.occurredAt,
            ),
        )
}
