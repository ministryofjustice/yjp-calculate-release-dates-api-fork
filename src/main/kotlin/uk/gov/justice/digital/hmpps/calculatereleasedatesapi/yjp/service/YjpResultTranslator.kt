package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculableSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceCalculation
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpAdjustmentParameters
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpCalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpEffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpFinalDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpFinalDateMetadata
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpInputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpRecordOfAdjustment
import java.time.LocalDate
import java.time.temporal.ChronoUnit.MONTHS

/**
 * Translates the engine's output into the YJP response shape. Every date comes from the engine;
 * [YjpMetadataBuilder] adds the YJP day of the week, status and message around it.
 *
 * TODO(yjp): unusedAdjustmentDays, TUSED, and real pastEffectiveDates in effectiveDatesPastAdjustments.
 */
@Component
class YjpResultTranslator {

  fun translate(
    output: CalculationOutput,
    request: YjpDtoCalculationRequest,
    remandDays: Int,
  ): YjpDtoCalculationResponse {
    val erdEligible = requireNotNull(request.erdEligible) { "erdEligible is checked by the validator" }
    // TODO(yjp): use request.remandDays() and taggedBailDays() from YjpRequestDeductions.kt, and drop the remandDays parameter
    val taggedBailDays = request.taggedBailAdjustment?.days ?: 0
    val dates = output.calculationResult.dates

    val etdDate = dates[ReleaseDateType.ETD]
    val etd = YjpMetadataBuilder.transferDate(etdDate, transferStatus(output, etdDate) { it.earlyTransferDate })

    val ltdDate = dates[ReleaseDateType.LTD]
    val ltd = YjpMetadataBuilder.transferDate(ltdDate, transferStatus(output, ltdDate) { it.latestTransferDate })

    // The engine has no ERD for a DTO. YJP API rule: the ERD is the ETD when eligible.
    val erd = if (erdEligible) etd else YjpMetadataBuilder.transferDate(null, NOT_ELIGIBLE)

    // TODO temp - get just first term, to refactor after consecutive is introduced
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

    // A DTO's expiry date is a SED: the engine gives a DTO SED, MTD, ETD and LTD, never SLED
    check(ReleaseDateType.SLED !in dates) { "Engine returned a SLED for a DTO-only booking" }
    val effectiveSled = requireNotNull(dates[ReleaseDateType.SED]) { "Engine returned no SED" }
    val effectiveMtd = requireNotNull(dates[ReleaseDateType.MTD]) { "Engine returned no MTD" }

    return YjpDtoCalculationResponse(
      calculatedTerms = output.sentences.map { sentence ->
        val calculation = sentence.sentenceCalculation
        //TODO after introduction of consecutive this should no longer be hardcoded
        // TODO(yjp): until then, request.firstTerm() from YjpRequestDeductions.kt names this rule
        val inputSentece: YjpDtoSentence = request.inputIndividualSentences[0]
        YjpCalculatedTerm(
          inputSentence = YjpInputSentence(from = inputSentece.from, durationMonths = inputSentece.durationMonths),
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
      effectiveDatesPastAdjustments = pastAdjustments(request),
      etd = etd,
      ltd = ltd,
      erd = erd,
      remandPeriodDays = remandDays,
    )
  }


  /** One record per adjustment in the request, remand first. The past effective dates are not calculated yet. */
  private fun pastAdjustments(request: YjpDtoCalculationRequest): List<YjpRecordOfAdjustment> = listOfNotNull(
    request.remandAdjustment?.let {
      YjpRecordOfAdjustment(REMAND, YjpAdjustmentParameters(name = REMAND, startDate = it.startDate), PLACEHOLDER_PAST_EFFECTIVE_DATES)
    },
    request.taggedBailAdjustment?.let {
      YjpRecordOfAdjustment(TAGGED_BAIL, YjpAdjustmentParameters(name = TAGGED_BAIL, days = it.days), PLACEHOLDER_PAST_EFFECTIVE_DATES)
    },
  )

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
    const val REMAND = "remand"
    const val TAGGED_BAIL = "taggedBail"

    // TODO(yjp): placeholder until the effective dates before each adjustment are calculated
    private val PLACEHOLDER_DATE: LocalDate = LocalDate.EPOCH
    private val PLACEHOLDER_FINAL_DATE = YjpFinalDate(
      data = PLACEHOLDER_DATE,
      metadata = YjpFinalDateMetadata(
        dayOfWeek = YjpMetadataBuilder.dayOfWeek(PLACEHOLDER_DATE),
        status = YjpMetadataBuilder.NOT_APPLIED,
        message = "Placeholder: not calculated yet",
      ),
    )
    private val PLACEHOLDER_PAST_EFFECTIVE_DATES = YjpEffectiveDates(
      totalNumberOfRemandAndTaggedBailDays = 0,
      sled = PLACEHOLDER_FINAL_DATE,
      mtd = PLACEHOLDER_FINAL_DATE,
    )
  }
}
