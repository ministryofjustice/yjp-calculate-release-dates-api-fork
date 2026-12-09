package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.AdjustmentType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.AbstractSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offender
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class YjpBookingService(
    private val calculationService: CalculationService //calc engine
) {
  fun getBooking(yjpInput: YjpInput): Booking {
    val offender = Offender(
      //CRDS uses the NOMIS prisoner number. Non needed for single DTO, might need later
      reference = UUID.randomUUID().toString(), 
      dateOfBirth = yjpInput.dateOfBirth,
      isActiveSexOffender = false, //how are we getting this
    )
    val dtoSentencesList = createAbstractSentence(yjpInput)
    val adjustments = createAdjustments(yjpInput)
    return Booking(offender, dtoSentencesList, adjustments)
  }

  fun createAbstractSentence(yjpInput: YjpInput): List<AbstractSentence> {
    val terms = yjpInput.inputIndividualSentences
    val identifiers: List<UUID> = terms.map { UUID.randomUUID() } // sentence id. 
    // TODO(yjp) we need to think about these identifiers when we support more than one sentence:
    // - we can use consecutiveToIndex similar to pass relationships between sentences from UI
    // - we can generate our own UUIDs for  identifiers and consecutiveSentenceUUIDs to link sentences
    
    return terms.mapIndexed { index, term ->
      DetentionAndTrainingOrderSentence(
        // YJP doesn't collect offence details. committedAt = null is allowed by the model.
        // The engine uses it to know which sentences run one after anothe for non DTO sentences
        offence = Offence(committedAt = null),
            
        duration = Duration(mapOf(ChronoUnit.MONTHS to term.durationMonths.toLong())),
        sentencedAt = term.from,
        identifier = identifiers[index],
        consecutiveSentenceUUIDs = term.consecutiveToIndex?.let { listOf(identifiers[it]) } ?: listOf(), //not needed for now
        lineSequence = index + 1,
      )
    }
  }

  fun createAdjustments(yjpInput: YjpInput): Adjustments {
    val adjustments = Adjustments()

    // With no sentences there is nothing to attach adjustments to, so return the empty list
    val sentences = yjpInput.inputIndividualSentences
    if (sentences.isEmpty()) {
      return adjustments
    }

    // We only work with 1 sentence for now; deductions apply to the first sentence
    val firstSentence = sentences[0]
    val firstSentenceDate = firstSentence.from

    // Remand
    val remand = yjpInput.remandAdjustment
    if (remand != null) {
      // Remand runs from the start date to the day before sentencing, as in the YJP API.
      // DAYS.between counts the start date but not the end date.
      val remandStartDate = remand.startDate
      val remandEndDate = firstSentenceDate.minusDays(1)
      val remandDays = ChronoUnit.DAYS.between(remandStartDate, firstSentenceDate).toInt()

      if (remandDays > 0) {
        val remandAdjustment = Adjustment(
          appliesToSentencesFrom = firstSentenceDate,
          numberOfDays = remandDays,
          fromDate = remandStartDate,
          toDate = remandEndDate,
        )
        adjustments.addAdjustment(AdjustmentType.REMAND, remandAdjustment)
      }
    }

    // Tagged bail
    val taggedBail = yjpInput.taggedBailAdjustment
    if (taggedBail != null) {
      val taggedBailDays = taggedBail.days

      if (taggedBailDays > 0) {
        // YJP only collects a number of days for tagged bail; fromDate/toDate are optional in the model
        val taggedBailAdjustment = Adjustment(
          appliesToSentencesFrom = firstSentenceDate,
          numberOfDays = taggedBailDays,
        )
        adjustments.addAdjustment(AdjustmentType.TAGGED_BAIL, taggedBailAdjustment)
      }
    }

    return adjustments
  }
  
  fun calculate (yjpInput: YjpInput) : CalculationOutput {
        val booking = getBooking(yjpInput)
        val calculationOutput = calculationService.calculateReleaseDates(booking, CalculationUserInputs(), false)
        return calculationOutput
    }
}
