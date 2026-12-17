package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculableSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceCalculation
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpCalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpEffectiveDates
import java.time.LocalDate
import java.time.temporal.ChronoUnit.MONTHS

/**
 * Translates the engine's output into the YJP response shape. Every date comes from the engine;
 * [YjpMetadataBuilder] adds the YJP day of the week, status and message around it.
 *
 * TODO(yjp): effectiveDatesPastAdjustments, unusedAdjustmentDays, TUSED and calculatedTerms[].inputSentence.
 */
@Component
class YjpResultTranslator {

  fun translate(
    output: CalculationOutput,
    erdEligible: Boolean,
    remandDays: Int,
    taggedBailDays: Int,
  ): YjpDtoCalculationResponse {
    val dates = output.calculationResult.dates
    val etdDate = dates[ReleaseDateType.ETD]
    val ltdDate = dates[ReleaseDateType.LTD]
    val etd = YjpMetadataBuilder.transferDate(etdDate, transferStatus(output, etdDate) { it.earlyTransferDate })
    val ltd = YjpMetadataBuilder.transferDate(ltdDate, transferStatus(output, ltdDate) { it.latestTransferDate })
    // The engine has no ERD for a DTO. YJP API rule: the ERD is the ETD when eligible.
    val erd = if (erdEligible) etd else YjpMetadataBuilder.transferDate(null, NOT_ELIGIBLE)

    // Like the YJP API, the effective-date wording is based on the first term
    val firstTerm = output.sentences.first()
    val firstCalculation = firstTerm.sentenceCalculation
    val totalDeductionDays = remandDays + taggedBailDays
    val outcome = YjpMetadataBuilder.adjustmentOutcome(
      sentenceStart = firstTerm.sentencedAt,
      unadjustedSled = firstCalculation.unadjustedExpiryDate,
      unadjustedMtd = firstCalculation.unadjustedDeterminateReleaseDate,
      remandDays = remandDays,
      taggedBailDays = taggedBailDays,
    )
    // The engine writes SED, not SLED, for a DTO
    val effectiveSled = requireNotNull(dates[ReleaseDateType.SLED] ?: dates[ReleaseDateType.SED]) { "Engine returned no SED or SLED" }
    val effectiveMtd = requireNotNull(dates[ReleaseDateType.MTD]) { "Engine returned no MTD" }

    return YjpDtoCalculationResponse(
      calculatedTerms = output.sentences.map { sentence ->
        val calculation = sentence.sentenceCalculation
        YjpCalculatedTerm(
          sentencedAt = sentence.sentencedAt,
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
      },
      effectiveDates = YjpEffectiveDates(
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
      ),
      etd = etd,
      ltd = ltd,
      erd = erd,
      remandPeriodDays = remandDays,
    )
  }

  /** The status comes from the length band of the sentence that produced the date, using the engine's own band checks. */
  private fun transferStatus(
    output: CalculationOutput,
    date: LocalDate?,
    transferDateOf: (SentenceCalculation) -> LocalDate?,
  ): String {
    if (date == null) return NOT_CALCULATED
    val sentence = output.sentences.firstOrNull { transferDateOf(it.sentenceCalculation) == date } ?: return NOT_CALCULATED
    return lengthBand(sentence)
  }

  private fun lengthBand(sentence: CalculableSentence): String = when {
    sentence.durationIsGreaterThanOrEqualTo(18, MONTHS) -> TWO_MONTHS
    sentence.durationIsGreaterThanOrEqualTo(8, MONTHS) -> ONE_MONTH
    else -> NOT_CALCULATED
  }

  companion object {
    const val ONE_MONTH = "1_month"
    const val TWO_MONTHS = "2_months"
    const val NOT_CALCULATED = "not_calculated"
    const val NOT_ELIGIBLE = "not_eligible"
  }
}
