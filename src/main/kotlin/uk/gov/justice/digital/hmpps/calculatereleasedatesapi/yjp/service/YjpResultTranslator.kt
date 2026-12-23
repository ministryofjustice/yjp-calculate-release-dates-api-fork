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
 * Translates the engine's output into the YJP response shape
 *
 * TODO: unusedAdjustmentDays and TUSED dont exist in CRDS calc engine.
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
    val etd = YjpMetadataBuilder.transferDate(etdDate, getTransferStatus(etdDate, TransferDateType.ETD, mtd))

    val ltdDate = dates[ReleaseDateType.LTD]
    val ltd = YjpMetadataBuilder.transferDate(ltdDate, getTransferStatus(ltdDate, TransferDateType.LTD, mtd))

    // The engine has no ERD for a DTO. YJP API rule: the ERD is the ETD when eligible.
    val erd = if (erdEligible) etd else YjpMetadataBuilder.transferDate(null, NOT_ELIGIBLE)

    return TransferDates(etd = etd, ltd = ltd, erd = erd)
  }

  // Restricting larger enum values to just the two transfer types
  private enum class TransferDateType { ETD, LTD }

  private fun getTransferStatus(releaseDate: LocalDate?, type: TransferDateType, mtd: LocalDate?): String {
    if (releaseDate == null || mtd == null) return NOT_CALCULATED

    return when (type) {
      TransferDateType.ETD -> when (releaseDate) {
        mtd.minusMonths(1) -> ONE_MONTH
        mtd.minusMonths(2) -> TWO_MONTHS
        else -> NOT_CALCULATED
      }
      TransferDateType.LTD -> when (releaseDate) {
        mtd.plusMonths(1) -> ONE_MONTH
        mtd.plusMonths(2) -> TWO_MONTHS
        else -> NOT_CALCULATED
      }
    }
  }

  companion object {
    const val ONE_MONTH = "1_month"
    const val TWO_MONTHS = "2_months"
    const val NOT_CALCULATED = "not_calculated"
    const val NOT_ELIGIBLE = "not_eligible"
  }
}
