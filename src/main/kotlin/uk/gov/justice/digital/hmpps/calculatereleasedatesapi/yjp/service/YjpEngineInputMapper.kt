package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.AdjustmentType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offender
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.BookingAssembler
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.DtoSentenceInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Turns a validated YJP request into the engine's Booking, through the shared BookingAssembler.
 * No NOMIS identifiers are made up: sentences are keyed "term-<index>".
 */
@Component
class YjpEngineInputMapper {

  fun toBooking(request: YjpDtoCalculationRequest): Booking {
    val terms = request.inputIndividualSentences
    val sentences = terms.mapIndexed { index, term ->
      BookingAssembler.dtoSentence(
        DtoSentenceInput(
          key = termKey(index),
          sentencedAt = term.from,
          duration = Duration(mapOf(ChronoUnit.MONTHS to term.durationMonths.toLong())),
          consecutiveToKey = term.consecutiveToIndex?.let(::termKey),
        ),
        lineSequence = index + 1,
      )
    }

    // Deductions are linked to the first term, as in the YJP API
    // TODO(yjp): use request.firstTerm(), remandDays() and taggedBailDays() from YjpRequestDeductions.kt
    val firstSentenceDate = terms.first().from
    val adjustments = Adjustments()
    val remandDays = remandDays(request)
    if (remandDays > 0) {
      adjustments.addAdjustment(
        AdjustmentType.REMAND,
        BookingAssembler.deductionFor(
          sentenceDate = firstSentenceDate,
          days = remandDays,
          from = request.remandAdjustment!!.startDate,
          to = firstSentenceDate.minusDays(1),
        ),
      )
    }
    val taggedBailDays = request.taggedBailAdjustment?.days ?: 0
    if (taggedBailDays > 0) {
      adjustments.addAdjustment(AdjustmentType.TAGGED_BAIL, BookingAssembler.deductionFor(firstSentenceDate, taggedBailDays))
    }

    return Booking(
      // Never the child's name: the reference is used for lookups and persistence in CRDS
      offender = Offender(reference = UUID.randomUUID().toString(), dateOfBirth = request.dateOfBirth!!),
      sentences = sentences,
      adjustments = adjustments,
    )
  }

  // TODO(yjp): replace with request.remandDays() from YjpRequestDeductions.kt, which is a copy of this
  /**
   * The number of remand days before the first sentence (as in the YJP API's calculateRemandDays)
   * Returns 0 when there is no remand, or when the remand starts on or after the sentence date.
   */
  fun remandDays(request: YjpDtoCalculationRequest): Int {
    val remand = request.remandAdjustment ?: return 0
    val sentenceStartDate = request.inputIndividualSentences.first().from

    val daysOnRemand = ChronoUnit.DAYS.between(remand.startDate, sentenceStartDate).toInt()
    return maxOf(daysOnRemand, 0)
  }

  companion object {
    fun termKey(index: Int) = "term-$index"
  }
}
