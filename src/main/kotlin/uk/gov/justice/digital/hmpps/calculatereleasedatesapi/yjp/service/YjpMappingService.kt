package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculableSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.CalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.InputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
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
 *
 * The mapper only reads engine results; it does not calculate. So effectiveDatesPastAdjustments (YJP's log of the
 * dates before each adjustment) is left null: the engine applies all deductions at once and keeps no such log.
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
      // Not provided by the engine: see the class comment
      effectiveDatesPastAdjustments = null,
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
}
