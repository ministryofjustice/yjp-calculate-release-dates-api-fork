package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpAdjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpCalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpEffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpInputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpRemandPeriod
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTransferDate
import java.time.LocalDate

/**
 * Translates the engine's output into the YJP response shape: the term dates before adjustments, the adjustments,
 * the effective dates after adjustments, and the transfer dates. Every date comes from the engine;
 * [YjpMetadataBuilder] adds the YJP day of the week, status and message around it.
 *
 * TODO(yjp): unusedAdjustmentDays and TUSED.
 */
@Component
class YjpResultTranslator {

  fun translate(
    output: CalculationOutput,
    request: YjpDtoCalculationRequest,
    remandDays: Int,
  ): YjpDtoCalculationResponse {
    val adjustments = adjustments(request, remandDays)
    val transferDates = transferDates(output, request)
    return YjpDtoCalculationResponse(
      calculatedTerms = calculatedTerms(output, request),
      adjustments = adjustments,
      effectiveDates = effectiveDates(output, adjustments),
      etd = transferDates.etd,
      ltd = transferDates.ltd,
      erd = transferDates.erd,
      unusedAdjustmentDays = 0, // Not calculated yet
    )
  }

  /** The term dates before adjustments, one per engine sentence. */
  private fun calculatedTerms(output: CalculationOutput, request: YjpDtoCalculationRequest): List<YjpCalculatedTerm> = output.sentences.map { sentence ->
    val calculation = sentence.sentenceCalculation
    // TODO after introduction of consecutive this should no longer be hardcoded
    val inputSentece: YjpDtoSentence = request.inputIndividualSentences[0]
    YjpCalculatedTerm(
      inputSentence = YjpInputSentence(from = inputSentece.from, durationMonths = inputSentece.durationMonths),
      totalDaysInTerm = calculation.numberOfDaysToSentenceExpiryDate,
      totalDaysMTD = calculation.numberOfDaysToDeterminateReleaseDate,
      sled = YjpMetadataBuilder.termDate(
        calculation.unadjustedExpiryDate,
        calculation.numberOfDaysToSentenceExpiryDate,
        sentence.sentencedAt,
        isMtd = false,
      ),
      mtd = YjpMetadataBuilder.termDate(
        calculation.unadjustedDeterminateReleaseDate,
        calculation.numberOfDaysToDeterminateReleaseDate,
        sentence.sentencedAt,
        isMtd = true,
      ),
    )
  }

  /**
   * The adjustments from the request. [remandDays] is the mapper's single calculation, the same number the engine was
   * given. Remand is null when there are no remand days: the engine is then given no remand either.
   */
  private fun adjustments(request: YjpDtoCalculationRequest, remandDays: Int): YjpAdjustments {
    val remand = request.remandAdjustment?.takeIf { remandDays > 0 }?.let {
      // Remand runs to the day before the first sentence date, as in the YJP API
      val sentenceStart = request.inputIndividualSentences.first().from
      YjpRemandPeriod(startDate = it.startDate, endDate = sentenceStart.minusDays(1), days = remandDays)
    }
    return YjpAdjustments(remand = remand, taggedBailDays = request.taggedBailAdjustment?.days ?: 0)
  }

  /** The effective dates after [adjustments]. The dates are the engine's; the statuses follow the YJP API. */
  private fun effectiveDates(output: CalculationOutput, adjustments: YjpAdjustments): YjpEffectiveDates {
    val dates = output.calculationResult.dates
    // A DTO's expiry date is a SED: the engine gives a DTO SED, MTD, ETD and LTD, never SLED
    check(ReleaseDateType.SLED !in dates) { "Engine returned a SLED for a DTO-only booking" }
    val effectiveSled = requireNotNull(dates[ReleaseDateType.SED]) { "Engine returned no SED" }
    val effectiveMtd = requireNotNull(dates[ReleaseDateType.MTD]) { "Engine returned no MTD" }

    // TODO temp - get just first term, to refactor after consecutive is introduced
    val firstTerm = output.sentences.first()
    val firstCalculation = firstTerm.sentenceCalculation
    val remandDays = adjustments.remand?.days ?: 0
    val totalDeductionDays = remandDays + adjustments.taggedBailDays
    val outcome = YjpMetadataBuilder.adjustmentOutcome(
      sentenceStart = firstTerm.sentencedAt,
      unadjustedSled = firstCalculation.unadjustedExpiryDate,
      unadjustedMtd = firstCalculation.unadjustedDeterminateReleaseDate,
      remandDays = remandDays,
      taggedBailDays = adjustments.taggedBailDays,
    )

    return YjpEffectiveDates(
      totalNumberOfRemandAndTaggedBailDays = totalDeductionDays,
      sled = YjpMetadataBuilder.finalDate(
        effectiveSled,
        outcome.sled,
        firstCalculation.unadjustedExpiryDate,
        totalDeductionDays,
        outcome.unusedAdjustmentDays,
      ),
      mtd = YjpMetadataBuilder.finalDate(
        effectiveMtd,
        outcome.mtd,
        firstCalculation.unadjustedDeterminateReleaseDate,
        totalDeductionDays,
        outcome.unusedAdjustmentDays,
      ),
      tused = null, // Not calculated yet
    )
  }

  private data class TransferDates(val etd: YjpTransferDate, val ltd: YjpTransferDate, val erd: YjpTransferDate)

  /** ETD, LTD and ERD. The engine works out ETD and LTD from the adjusted MTD. */
  private fun transferDates(output: CalculationOutput, request: YjpDtoCalculationRequest): TransferDates {
    val erdEligible = requireNotNull(request.erdEligible) { "erdEligible is checked by the validator" }
    val dates = output.calculationResult.dates

    val mtd = dates[ReleaseDateType.MTD]

    val etdDate = dates[ReleaseDateType.ETD]
    val etd = YjpMetadataBuilder.transferDate(etdDate, etdStatus(etdDate, mtd))

    val ltdDate = dates[ReleaseDateType.LTD]
    val ltd = YjpMetadataBuilder.transferDate(ltdDate, ltdStatus(ltdDate, mtd))

    // The engine has no ERD for a DTO. YJP API rule: the ERD is the ETD when eligible.
    val erd = if (erdEligible) etd else YjpMetadataBuilder.transferDate(null, NOT_ELIGIBLE)

    return TransferDates(etd = etd, ltd = ltd, erd = erd)
  }

  // The engine sets ETD to 1 or 2 months before the MTD, and LTD to 1 or 2 months after it, depending on the sentence
  // length (SentenceAdjustedCalculationService, BookingExtractionService). We read which one it chose from the dates,
  // so the length rules live only in the engine.

  private fun etdStatus(etd: LocalDate?, mtd: LocalDate?): String = when {
    etd == null || mtd == null -> NOT_CALCULATED
    etd == mtd.minusMonths(1) -> ONE_MONTH
    etd == mtd.minusMonths(2) -> TWO_MONTHS
    else -> NOT_CALCULATED
  }

  private fun ltdStatus(ltd: LocalDate?, mtd: LocalDate?): String = when {
    ltd == null || mtd == null -> NOT_CALCULATED
    ltd == mtd.plusMonths(1) -> ONE_MONTH
    ltd == mtd.plusMonths(2) -> TWO_MONTHS
    else -> NOT_CALCULATED
  }

  companion object {
    const val ONE_MONTH = "1_month"
    const val TWO_MONTHS = "2_months"
    const val NOT_CALCULATED = "not_calculated"
    const val NOT_ELIGIBLE = "not_eligible"
  }
}
