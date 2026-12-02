package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.SentenceType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.ExternalSentenceId
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Recall
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.ImportantDates.PCSC_COMMENCEMENT_DATE
import java.time.LocalDate
import java.util.UUID

/**
 * Source-neutral input for a detention and training order (DTO) sentence.
 *
 * [key] identifies the sentence within one booking. The NOMIS route uses "bookingId-sentenceSequence",
 * so the generated UUIDs match [generateUUIDForSentence]. Other callers can use any key that is unique
 * within the booking.
 */
data class DtoSentenceInput(
  val key: String,
  val sentencedAt: LocalDate,
  val duration: Duration,
  val consecutiveToKey: String? = null,
  val offence: Offence = Offence(committedAt = null),
)

/**
 * Builds the engine's [uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking] parts from
 * source-neutral inputs. Shared by the NOMIS route (TransformFunctions) and any other route, so the
 * conversion rules exist only once.
 */
object BookingAssembler {

  fun sentenceId(key: String): UUID = UUID.nameUUIDFromBytes(key.toByteArray())

  fun dtoSentence(
    input: DtoSentenceInput,
    caseSequence: Int? = null,
    lineSequence: Int? = null,
    externalSentenceId: ExternalSentenceId? = null,
    caseReference: String? = null,
    recall: Recall? = null,
  ): DetentionAndTrainingOrderSentence = DetentionAndTrainingOrderSentence(
    sentencedAt = input.sentencedAt,
    duration = input.duration,
    offence = input.offence,
    identifier = sentenceId(input.key),
    consecutiveSentenceUUIDs = input.consecutiveToKey?.let { listOf(sentenceId(it)) } ?: listOf(),
    caseSequence = caseSequence,
    lineSequence = lineSequence,
    externalSentenceId = externalSentenceId,
    caseReference = caseReference,
    recall = recall,
  )

  /**
   * A deduction (for example remand or tagged bail) linked to a sentence. The engine applies it only to
   * sentences whose sentence date equals [sentenceDate].
   */
  fun deductionFor(
    sentenceDate: LocalDate,
    days: Int,
    from: LocalDate? = null,
    to: LocalDate? = null,
  ): Adjustment = Adjustment(
    fromDate = from,
    toDate = to,
    appliesToSentencesFrom = sentenceDate,
    numberOfDays = days,
  )
}

/**
 * A DTO sentenced before PCSC commencement (28 June 2022) can't have remand or tagged bail.
 * Shared by PrePcscDtoAdjustmentValidator and non-NOMIS callers.
 */
fun isPrePcscDtoWithDeductions(
  sentenceType: SentenceType?,
  sentenceDate: LocalDate,
  hasRemandOrTaggedBail: Boolean,
): Boolean = hasRemandOrTaggedBail &&
  sentenceType == SentenceType.DetentionAndTrainingOrder &&
  sentenceDate.isBefore(PCSC_COMMENCEMENT_DATE)
