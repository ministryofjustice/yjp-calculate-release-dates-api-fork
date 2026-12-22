package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculableSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.AdjustmentParameters
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.CalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDatesPastAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.InputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Maps the CRDS engine's CalculationOutput to the YJP API response shape.
 *
 * Must be called in-process on the CalculationOutput object (not on its JSON): most of what YJP needs lives on
 * each sentence's sentenceCalculation, which is @JsonIgnore'd in the JSON response.
 *
 * Where each value comes from:
 * - calculatedTerms (before adjustments): sentence.sentenceCalculation unadjusted dates and day counts
 * - effectiveDates (after adjustments): calculationResult.dates SED and MTD
 * - etd / ltd: calculationResult.dates ETD and LTD
 * - erd: not produced by the engine. In YJP it equals ETD when the child is ERD eligible, which only the input knows
 * - unusedAdjustmentDays: deductions beyond the custodial period (engine's numberOfDaysToAddToLicenceExpiryDate)
 * - effectiveDatesPastAdjustments: the dates as they were before each adjustment. The engine applies all deductions
 *   at once and keeps no record of them, so they are laid out here from engine values (the unadjusted dates and the
 *   adjustment days), one per adjustment: remand first, then tagged bail, as in the YJP API
 */
@Service
class YjpMappingService {

  fun map(calculationOutput: CalculationOutput, yjpInput: YjpInput? = null): YjpOutput {
    val dates = calculationOutput.calculationResult.dates
    val calculatedSentences = calculationOutput.sentences.filter { it.isCalculationInitialised() }

    // TODO(yjp) single DTO only for now: adjustments and effective dates are taken from the first sentence,
    // as YjpBookingService attaches all adjustments to the first sentence
    val firstSentence = calculatedSentences.firstOrNull()
    val adjustments = firstSentence?.sentenceCalculation?.adjustments

    val etd = dates[ReleaseDateType.ETD]

    return YjpOutput(
      calculatedTerms = calculatedSentences.map { toCalculatedTerm(it) },
      effectiveDates = EffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = adjustments?.deductions?.toInt(),
        sled = dates[ReleaseDateType.SED],
        mtd = dates[ReleaseDateType.MTD],
        tused = dates[ReleaseDateType.TUSED],
      ),
      effectiveDatesPastAdjustments = firstSentence?.let { toEffectiveDatesPastAdjustments(it) } ?: emptyList(),
      ltd = dates[ReleaseDateType.LTD],
      etd = etd,
      erd = if (yjpInput?.erdEligible == true) etd else null,
      // requires investigation: the engine's numberOfDaysToAddToLicenceExpiryDate is the number of days beyond the custodial period, but YJP API's unusedAdjustmentDays is the number of days beyond the licence expiry date, which may be different if there are adjustments to the licence expiry date (e.g. remand or tagged bail). For now, we use the engine's value, but this may need to be changed if YJP API expects a different value.
      unusedAdjustmentDays = firstSentence?.sentenceCalculation?.numberOfDaysToAddToLicenceExpiryDate,
      remandPeriodDays = adjustments?.remand?.toInt(),
    )
  }

  private fun toCalculatedTerm(sentence: CalculableSentence): CalculatedTerm {
    val calculation = sentence.sentenceCalculation
    return CalculatedTerm(
      inputSentence = InputSentence(
        from = sentence.sentencedAt,
        durationMonths = (sentence as? DetentionAndTrainingOrderSentence)
          ?.duration?.durationElements?.get(ChronoUnit.MONTHS)?.toInt(),
      ),
      totalDaysInTerm = calculation.numberOfDaysToSentenceExpiryDate,
      totalDaysMTD = calculation.numberOfDaysToDeterminateReleaseDate, //
      sled = calculation.unadjustedExpiryDate,
      mtd = calculation.unadjustedDeterminateReleaseDate,
    )
  }

  /*
   * The past adjustments, one per adjustment applied, in the YJP API's order: remand first, then tagged bail.
   * Each one holds the effective dates as they were BEFORE that adjustment. Adjustments of 0 days are left out.
   */
  private fun toEffectiveDatesPastAdjustments(sentence: CalculableSentence): List<EffectiveDatesPastAdjustment> {
    val remandDays = sentence.sentenceCalculation.adjustments.remand.toInt()
    val taggedBailDays = sentence.sentenceCalculation.adjustments.taggedBail.toInt()
    val pastAdjustments = mutableListOf<EffectiveDatesPastAdjustment>()

    if (remandDays > 0) {
      pastAdjustments.add(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "remand",
          // YjpBookingService counts remand from its start date up to the day before sentencing,
          // so the start date is the sentence date minus the remand days
          adjustmentParameters = AdjustmentParameters(name = "remand", startDate = sentence.sentencedAt.minusDays(remandDays.toLong())),
          // Remand is applied first, so nothing has been deducted before it
          pastEffectiveDates = effectiveDatesAfterDeducting(0, sentence),
        ),
      )
    }

    if (taggedBailDays > 0) {
      pastAdjustments.add(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "taggedBail",
          adjustmentParameters = AdjustmentParameters(name = "taggedBail", days = taggedBailDays),
          // Tagged bail is applied after remand, so only the remand days have been deducted before it
          pastEffectiveDates = effectiveDatesAfterDeducting(remandDays, sentence),
        ),
      )
    }

    return pastAdjustments
  }

  // The sentence's unadjusted SLED and MTD with the given number of days deducted
  private fun effectiveDatesAfterDeducting(days: Int, sentence: CalculableSentence): EffectiveDates = EffectiveDates(
    totalNumberOfRemandAndTaggedBailDays = days,
    sled = deduct(sentence.sentenceCalculation.unadjustedExpiryDate, days, sentence.sentencedAt),
    mtd = deduct(sentence.sentenceCalculation.unadjustedDeterminateReleaseDate, days, sentence.sentencedAt),
  )

  // A date never moves before the sentence date: it collapses to it, as the engine does with the final dates
  private fun deduct(date: LocalDate, days: Int, sentenceDate: LocalDate): LocalDate = maxOf(date.minusDays(days.toLong()), sentenceDate)
}
