package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculableSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceCalculation
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthCalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthEffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthTransferDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthTransferMetadata
import java.time.LocalDate
import java.time.temporal.ChronoUnit.MONTHS

/**
 * Minimal translation of the engine's output into the YJP response shape.
 *
 * TODO(youth): full YJP wording, day of the week, SLED/MTD statuses (applied / collapsed / collapsed-unused),
 *  effectiveDatesPastAdjustments and unusedAdjustmentDays. Out of scope for spike 2.
 */
@Component
class YouthResultTranslator {

  fun translate(
    output: CalculationOutput,
    erdEligible: Boolean,
    remandDays: Int,
    taggedBailDays: Int,
  ): YouthDtoCalculationResponse {
    val dates = output.calculationResult.dates
    val etdDate = dates[ReleaseDateType.ETD]
    val ltdDate = dates[ReleaseDateType.LTD]
    val etd = YouthTransferDate(etdDate, YouthTransferMetadata(transferStatus(output, etdDate) { it.earlyTransferDate }))
    val ltd = YouthTransferDate(ltdDate, YouthTransferMetadata(transferStatus(output, ltdDate) { it.latestTransferDate }))
    // The engine has no ERD (mismatch M4). YJP API rule: the ERD is the ETD when eligible.
    val erd = if (erdEligible) etd else YouthTransferDate(null, YouthTransferMetadata(NOT_ELIGIBLE))

    return YouthDtoCalculationResponse(
      calculatedTerms = output.sentences.map { sentence ->
        val calculation = sentence.sentenceCalculation
        YouthCalculatedTerm(
          sentencedAt = sentence.sentencedAt,
          totalDaysInTerm = calculation.numberOfDaysToSentenceExpiryDate,
          totalDaysMTD = calculation.numberOfDaysToDeterminateReleaseDate,
          sled = YouthDate(calculation.unadjustedExpiryDate),
          mtd = YouthDate(calculation.unadjustedDeterminateReleaseDate),
        )
      },
      effectiveDates = YouthEffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = remandDays + taggedBailDays,
        // The engine writes SED, not SLED, for a DTO (mismatch M5)
        sled = YouthDate(requireNotNull(dates[ReleaseDateType.SLED] ?: dates[ReleaseDateType.SED]) { "Engine returned no SED or SLED" }),
        mtd = YouthDate(requireNotNull(dates[ReleaseDateType.MTD]) { "Engine returned no MTD" }),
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
