package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceAdjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceCalculation
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.AdjustmentParameters
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.InputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/*
 * YjpBookingService returns a CalculationOutput from the engine, which is passed to the mapping service.
 * The mapping service returns a YjpOutput object.
 *
 * Unit tests: the engine's per-sentence SentenceCalculation is stubbed (see calculatedDtoSentence below).
 * YjpMappingScenarioTest runs the same mapping against the real engine for every YJP test case.
 */

// 11 month DTO from 29 June 2026: a 334 day term (SLED 28 May 2027) with a 167 day custodial period (MTD 12 Dec 2026)
private val SENTENCE_DATE: LocalDate = LocalDate.of(2026, 6, 29)
private const val DURATION_MONTHS = 11
private const val DAYS_IN_TERM = 334
private const val DAYS_TO_MTD = 167
private val UNADJUSTED_SLED: LocalDate = LocalDate.of(2027, 5, 28)
private val UNADJUSTED_MTD: LocalDate = LocalDate.of(2026, 12, 12)

// Base objects: each test copies them, changing only what it needs
private val emptyCalculationResult = CalculationResult(
  dates = emptyMap(),
  effectiveSentenceLength = Period.ZERO,
)

private val emptyCalculationOutput = CalculationOutput(
  sentences = emptyList(),
  sentenceGroup = emptyList(),
  calculationResult = emptyCalculationResult,
)

class YjpMappingServiceTest {
  private val yjpMappingService = YjpMappingService()

  @Nested
  @DisplayName("Given a CalculationOutput with no calculated sentences")
  inner class NoCalculatedSentences {

    @Test
    fun `map function accepts CalculationOutput as an input`() {
      val calculationOutput = emptyCalculationOutput

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result).isNotNull
    }

    @Test
    fun `map function returns an empty YjpOutput`() {
      val calculationOutput = emptyCalculationOutput

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result).isEqualTo(
        YjpOutput(
          calculatedTerms = listOf(),
          effectiveDates = EffectiveDates(),
          effectiveDatesPastAdjustments = listOf(),
          ltd = null,
          etd = null,
          erd = null,
          unusedAdjustmentDays = null,
          remandPeriodDays = null,
        ),
      )
    }

    @Test
    fun `ignores a sentence the engine has not calculated`() {
      val uncalculatedSentence = DetentionAndTrainingOrderSentence(
        offence = Offence(committedAt = null),
        duration = Duration(mapOf(ChronoUnit.MONTHS to 11L)),
        sentencedAt = SENTENCE_DATE,
      )
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(uncalculatedSentence),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.calculatedTerms).isEmpty()
      assertThat(result.effectiveDatesPastAdjustments).isEmpty()
    }
  }

  @Nested
  @DisplayName("Release dates from the calculation result")
  inner class ReleaseDates {

    @Test
    fun `maps LTD to ltd`() {
      val ltdDate = LocalDate.of(2024, 1, 1)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.LTD to ltdDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.ltd).isEqualTo(ltdDate)
    }

    @Test
    fun `maps ETD to etd`() {
      val etdDate = LocalDate.of(2022, 1, 2)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etdDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.etd).isEqualTo(etdDate)
    }

    @Test
    fun `maps ETD and LTD together`() {
      val etdDate = LocalDate.of(2022, 1, 2)
      val ltdDate = LocalDate.of(2023, 1, 3)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etdDate, ReleaseDateType.LTD to ltdDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.etd).isEqualTo(etdDate)
      assertThat(result.ltd).isEqualTo(ltdDate)
    }

    @Test
    fun `leaves etd and ltd null when the engine does not calculate them`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.etd).isNull()
      assertThat(result.ltd).isNull()
    }
  }

  @Nested
  @DisplayName("Effective dates (after adjustments)")
  inner class EffectiveDatesAfterAdjustments {

    @Test
    fun `map function converts CalculationOutput SED to YjpOutput sled`() {
      val sedDate = LocalDate.of(2024, 5, 10)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.SED to sedDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.sled).isEqualTo(sedDate)
    }

    @Test
    fun `maps MTD to mtd`() {
      val mtdDate = LocalDate.of(2023, 8, 15)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.MTD to mtdDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.mtd).isEqualTo(mtdDate)
    }

    @Test
    fun `map function CalculationOutput SED to YJPOutput sled and mtd values`() {
      val sedDate = LocalDate.of(2024, 5, 10)
      val mtdDate = LocalDate.of(2023, 8, 15)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.SED to sedDate, ReleaseDateType.MTD to mtdDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.sled).isEqualTo(sedDate)
      assertThat(result.effectiveDates?.mtd).isEqualTo(mtdDate)
    }

    @Test
    fun `maps TUSED to tused`() {
      val tusedDate = LocalDate.of(2025, 5, 5)
      val calculationOutput = emptyCalculationOutput.copy(
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.TUSED to tusedDate)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.tused).isEqualTo(tusedDate)
    }

    @Test
    fun `leaves tused null when the engine gives no TUSED`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.tused).isNull()
    }

    // verify - the use of calculationResult.dates for the effective dates, not the sentence's adjusted dates, which are used for the calculated terms
    @Test
    fun `uses the adjusted dates, not the unadjusted dates of the sentence`() {
      val testRemandDays: Long = 15
      val adjustedSled = UNADJUSTED_SLED.minusDays(testRemandDays)
      val adjustedMtd = UNADJUSTED_MTD.minusDays(testRemandDays)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = testRemandDays)),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.SED to adjustedSled, ReleaseDateType.MTD to adjustedMtd)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.sled).isEqualTo(adjustedSled)
      assertThat(result.effectiveDates?.mtd).isEqualTo(adjustedMtd)
    }

    // verify correct method of totaling remand and tagged bail days, as YJP API does not expose them separately
    @Test
    fun `totals remand and tagged bail days`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15, taggedBailDays = 4)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.totalNumberOfRemandAndTaggedBailDays).isEqualTo(19)
    }

    @Test
    fun `totals zero days when there are no adjustments`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDates?.totalNumberOfRemandAndTaggedBailDays).isEqualTo(0)
    }
  }

  @Nested
  @DisplayName("Calculated terms (before adjustments)")
  inner class CalculatedTermsBeforeAdjustments {

    @Test
    fun `creates one calculated term per calculated sentence`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(), calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.calculatedTerms).hasSize(2)
    }

    @Test
    fun `echoes the sentence date and duration as the input sentence`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(sentenceDate = LocalDate.of(2026, 6, 1), durationMonths = 4)),
      )

      val term = yjpMappingService.map(calculationOutput).calculatedTerms!!.single()

      assertThat(term.inputSentence).isEqualTo(InputSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 4))
    }

    @Test
    fun `maps the number of days in the term and to the MTD`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(daysInTerm = 122, daysToMtd = 61)),
      )

      val term = yjpMappingService.map(calculationOutput).calculatedTerms!!.single()

      assertThat(term.totalDaysInTerm).isEqualTo(122)
      assertThat(term.totalDaysMTD).isEqualTo(61)
    }

    @Test
    fun `uses the unadjusted sled and mtd of the sentence, not the adjusted dates`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15)),
        calculationResult = emptyCalculationResult.copy(
          dates = mapOf(
            ReleaseDateType.SED to UNADJUSTED_SLED.minusDays(15),
            ReleaseDateType.MTD to UNADJUSTED_MTD.minusDays(15),
          ),
        ),
      )

      val term = yjpMappingService.map(calculationOutput).calculatedTerms!!.single()

      assertThat(term.sled).isEqualTo(UNADJUSTED_SLED)
      assertThat(term.mtd).isEqualTo(UNADJUSTED_MTD)
    }
  }

  @Nested
  @DisplayName("Early release date (erd)")
  inner class EarlyReleaseDate {

    @Test
    fun `is the ETD when the child is eligible for early release`() {
      val etd = LocalDate.of(2026, 11, 12)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etd)),
      )

      val result = yjpMappingService.map(calculationOutput, YjpInput(erdEligible = true))

      assertThat(result.erd).isEqualTo(etd)
    }

    @Test
    fun `is null when the child is not eligible for early release`() {
      val etd = LocalDate.of(2026, 11, 12)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etd)),
      )

      val result = yjpMappingService.map(calculationOutput, YjpInput(erdEligible = false))

      assertThat(result.erd).isNull()
    }

    @Test
    fun `is null when eligibility is not given`() {
      val etd = LocalDate.of(2026, 11, 12)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etd)),
      )

      val result = yjpMappingService.map(calculationOutput, YjpInput(erdEligible = null))

      assertThat(result.erd).isNull()
    }

    @Test
    fun `is null when no YjpInput is passed`() {
      val etd = LocalDate.of(2026, 11, 12)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ETD to etd)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.erd).isNull()
    }

    @Test
    fun `is null when eligible but there is no ETD, as for terms under 8 months`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput, YjpInput(erdEligible = true))

      assertThat(result.erd).isNull()
    }

    @Test
    fun `is not taken from ESED, the unadjusted sentence end date`() {
      val etd = LocalDate.of(2026, 11, 12)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
        calculationResult = emptyCalculationResult.copy(dates = mapOf(ReleaseDateType.ESED to UNADJUSTED_SLED, ReleaseDateType.ETD to etd)),
      )

      val result = yjpMappingService.map(calculationOutput, YjpInput(erdEligible = true))

      assertThat(result.erd).isNotEqualTo(UNADJUSTED_SLED)
    }
  }

  @Nested
  @DisplayName("Remand and unused adjustment days")
  inner class RemandAndUnusedAdjustmentDays {

    @Test
    fun `remandPeriodDays counts remand only, not tagged bail`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 10, taggedBailDays = 5)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.remandPeriodDays).isEqualTo(10)
    }

    @Test
    fun `remandPeriodDays is zero when there is no remand`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(taggedBailDays = 15)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.remandPeriodDays).isEqualTo(0)
    }

    @Test
    fun `unusedAdjustmentDays are the deductions the custodial period could not use`() {
      // 4 month DTO, 61 day custodial period, 70 days remand: 9 days unused
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(daysToMtd = 61, remandDays = 70, unusedDeductionDays = 9)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.unusedAdjustmentDays).isEqualTo(9)
    }

    @Test
    fun `unusedAdjustmentDays is zero when all deductions are used`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.unusedAdjustmentDays).isEqualTo(0)
    }
  }

  @Nested
  @DisplayName("Past adjustments (effectiveDatesPastAdjustments)")
  inner class EffectiveDatesPastAdjustments {

    @Test
    fun `is empty when there are no adjustments`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence()),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDatesPastAdjustments).isEmpty()
    }

    @Test
    fun `has one remand past adjustment holding the dates before remand was applied`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15)),
      )

      val result = yjpMappingService.map(calculationOutput)

      val remandPastAdjustment = result.effectiveDatesPastAdjustments!!.single()
      assertThat(remandPastAdjustment.adjustmentReason).isEqualTo("remand")
      assertThat(remandPastAdjustment.pastEffectiveDates).isEqualTo(
        EffectiveDates(totalNumberOfRemandAndTaggedBailDays = 0, sled = UNADJUSTED_SLED, mtd = UNADJUSTED_MTD),
      )
    }

    @Test
    fun `gives the remand start date as the sentence date minus the remand days`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15)),
      )

      val result = yjpMappingService.map(calculationOutput)

      val remandPastAdjustment = result.effectiveDatesPastAdjustments!!.single()
      assertThat(remandPastAdjustment.adjustmentParameters).isEqualTo(
        AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 6, 14)),
      )
    }

    @Test
    fun `has one tagged bail past adjustment with the number of days`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(taggedBailDays = 15)),
      )

      val result = yjpMappingService.map(calculationOutput)

      val taggedBailPastAdjustment = result.effectiveDatesPastAdjustments!!.single()
      assertThat(taggedBailPastAdjustment.adjustmentReason).isEqualTo("taggedBail")
      assertThat(taggedBailPastAdjustment.adjustmentParameters).isEqualTo(AdjustmentParameters(name = "taggedBail", days = 15))
      assertThat(taggedBailPastAdjustment.pastEffectiveDates).isEqualTo(
        EffectiveDates(totalNumberOfRemandAndTaggedBailDays = 0, sled = UNADJUSTED_SLED, mtd = UNADJUSTED_MTD),
      )
    }

    @Test
    fun `applies remand before tagged bail`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15, taggedBailDays = 4)),
      )

      val result = yjpMappingService.map(calculationOutput)

      assertThat(result.effectiveDatesPastAdjustments!!.map { it.adjustmentReason })
        .containsExactly("remand", "taggedBail")
    }

    @Test
    fun `the tagged bail past adjustment holds the dates after remand was applied`() {
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(calculatedDtoSentence(remandDays = 15, taggedBailDays = 4)),
      )

      val result = yjpMappingService.map(calculationOutput)

      val taggedBailPastAdjustment = result.effectiveDatesPastAdjustments!![1]
      assertThat(taggedBailPastAdjustment.pastEffectiveDates).isEqualTo(
        EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 15,
          sled = LocalDate.of(2027, 5, 13),
          mtd = LocalDate.of(2026, 11, 27),
        ),
      )
    }

    @Test
    fun `past dates collapse to the sentence date rather than fall before it`() {
      // 4 month DTO from 1 June 2026: MTD 31 July 2026 is 61 days in, so 70 days remand overshoots it
      val sentenceDate = LocalDate.of(2026, 6, 1)
      val calculationOutput = emptyCalculationOutput.copy(
        sentences = listOf(
          calculatedDtoSentence(
            sentenceDate = sentenceDate,
            durationMonths = 4,
            daysInTerm = 122,
            daysToMtd = 61,
            unadjustedSled = LocalDate.of(2026, 9, 30),
            unadjustedMtd = LocalDate.of(2026, 7, 31),
            remandDays = 70,
            taggedBailDays = 5,
            unusedDeductionDays = 14,
          ),
        ),
      )

      val taggedBailPastAdjustment = yjpMappingService.map(calculationOutput).effectiveDatesPastAdjustments!![1]

      assertThat(taggedBailPastAdjustment.pastEffectiveDates?.mtd).isEqualTo(sentenceDate)
      assertThat(taggedBailPastAdjustment.pastEffectiveDates?.sled).isEqualTo(LocalDate.of(2026, 7, 22))
    }
  }

  /**
   * A DTO sentence as the engine leaves it after calculating. The SentenceCalculation is stubbed, because building a
   * real one needs the whole engine; YjpMappingScenarioTest covers the real engine.
   * Defaults are the 11 month DTO from 29 June 2026 in yjp-test-cases.json, with no adjustments.
   */
  private fun calculatedDtoSentence(
    sentenceDate: LocalDate = SENTENCE_DATE,
    durationMonths: Int = DURATION_MONTHS,
    daysInTerm: Int = DAYS_IN_TERM,
    daysToMtd: Int = DAYS_TO_MTD,
    unadjustedSled: LocalDate = UNADJUSTED_SLED,
    unadjustedMtd: LocalDate = UNADJUSTED_MTD,
    remandDays: Long = 0,
    taggedBailDays: Long = 0,
    unusedDeductionDays: Int = 0,
  ): DetentionAndTrainingOrderSentence {
    val sentence = DetentionAndTrainingOrderSentence(
      offence = Offence(committedAt = null),
      duration = Duration(mapOf(ChronoUnit.MONTHS to durationMonths.toLong())),
      sentencedAt = sentenceDate,
    )
    sentence.sentenceCalculation = mock<SentenceCalculation> {
      on { adjustments } doReturn SentenceAdjustments(remand = remandDays, taggedBail = taggedBailDays)
      on { numberOfDaysToSentenceExpiryDate } doReturn daysInTerm
      on { numberOfDaysToDeterminateReleaseDate } doReturn daysToMtd
      on { unadjustedExpiryDate } doReturn unadjustedSled
      on { unadjustedDeterminateReleaseDate } doReturn unadjustedMtd
      on { numberOfDaysToAddToLicenceExpiryDate } doReturn unusedDeductionDays
    }
    return sentence
  }
}
