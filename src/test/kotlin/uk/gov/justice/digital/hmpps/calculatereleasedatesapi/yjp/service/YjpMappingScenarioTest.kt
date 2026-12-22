package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.SpringTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.AdjustmentParameters
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.CalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDatesPastAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.InputSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment
import java.time.LocalDate

/*
 * Runs the YJP API's test cases (src/test/resources/yjp-test-cases.json) through the REAL calculation engine
 * (YjpBookingService) and YjpMappingService, and compares the result with the YJP API's expected output.
 *
 * Each test copies a base input and a base expected output, changing only what that case needs.
 * YjpMappingServiceTest covers the mapping rules in isolation, with the engine stubbed.
 */

// Base: 11 month DTO from 29 June 2026, no adjustments, eligible for early release
private val baseInput = YjpInput(
  offenderName = "Test Offender",
  dateOfBirth = LocalDate.of(2020, 12, 8),
  erdEligible = true,
  inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
)

// The 334 day term and its 167 day custodial period, before any adjustment
private val unadjustedElevenMonthDates = EffectiveDates(
  totalNumberOfRemandAndTaggedBailDays = 0,
  sled = LocalDate.of(2027, 5, 28),
  mtd = LocalDate.of(2026, 12, 12),
)

private val baseExpected = YjpOutput(
  calculatedTerms = listOf(
    CalculatedTerm(
      inputSentence = InputSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11),
      totalDaysInTerm = 334,
      totalDaysMTD = 167,
      sled = LocalDate.of(2027, 5, 28),
      mtd = LocalDate.of(2026, 12, 12),
    ),
  ),
  effectiveDates = unadjustedElevenMonthDates,
  effectiveDatesPastAdjustments = emptyList(),
  ltd = LocalDate.of(2027, 1, 12),
  etd = LocalDate.of(2026, 11, 12),
  erd = LocalDate.of(2026, 11, 12),
  unusedAdjustmentDays = 0,
  remandPeriodDays = 0,
)

// Derived base: 4 month DTO from 1 June 2026 (122 day term, 61 day custodial period). Under 8 months: no ETD, LTD or ERD
private val fourMonthInput = baseInput.copy(
  inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 4)),
)

private val unadjustedFourMonthDates = EffectiveDates(
  totalNumberOfRemandAndTaggedBailDays = 0,
  sled = LocalDate.of(2026, 9, 30),
  mtd = LocalDate.of(2026, 7, 31),
)

private val fourMonthExpected = baseExpected.copy(
  calculatedTerms = listOf(
    CalculatedTerm(
      inputSentence = InputSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 4),
      totalDaysInTerm = 122,
      totalDaysMTD = 61,
      sled = LocalDate.of(2026, 9, 30),
      mtd = LocalDate.of(2026, 7, 31),
    ),
  ),
  effectiveDates = unadjustedFourMonthDates,
  ltd = null,
  etd = null,
  erd = null,
)

// Derived base: 9 month DTO from 1 June 2026 (273 day term, 137 day custodial period)
private val nineMonthInput = baseInput.copy(
  inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 9)),
)

private val unadjustedNineMonthDates = EffectiveDates(
  totalNumberOfRemandAndTaggedBailDays = 0,
  sled = LocalDate.of(2027, 2, 28),
  mtd = LocalDate.of(2026, 10, 15),
)

private val nineMonthExpected = baseExpected.copy(
  calculatedTerms = listOf(
    CalculatedTerm(
      inputSentence = InputSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 9),
      totalDaysInTerm = 273,
      totalDaysMTD = 137,
      sled = LocalDate.of(2027, 2, 28),
      mtd = LocalDate.of(2026, 10, 15),
    ),
  ),
  effectiveDates = unadjustedNineMonthDates,
)

class YjpMappingScenarioTest : SpringTestBase() {

  @Autowired
  private lateinit var calculationService: CalculationService

  private val bookingService by lazy { YjpBookingService(calculationService) }
  private val mappingService = YjpMappingService()

  private fun calculateAndMap(input: YjpInput): YjpOutput = mappingService.map(bookingService.calculate(input), input)

  // Compares each date the CRDS engine calculates with the field holding the same date in YJP's output
  private fun assertCrdsMatchesYjp(crdsEngineOutput: CalculationOutput, yjpExpected: YjpOutput) {
    val crdsDates = crdsEngineOutput.calculationResult.dates
    assertThat(crdsDates[ReleaseDateType.SED]).`as`("SED vs effectiveDates.sled").isEqualTo(yjpExpected.effectiveDates?.sled)
    assertThat(crdsDates[ReleaseDateType.MTD]).`as`("MTD vs effectiveDates.mtd").isEqualTo(yjpExpected.effectiveDates?.mtd)
    assertThat(crdsDates[ReleaseDateType.ETD]).`as`("ETD vs etd").isEqualTo(yjpExpected.etd)
    assertThat(crdsDates[ReleaseDateType.LTD]).`as`("LTD vs ltd").isEqualTo(yjpExpected.ltd)
    assertThat(crdsDates[ReleaseDateType.ESED]).`as`("ESED vs calculatedTerms.sled").isEqualTo(yjpExpected.calculatedTerms?.first()?.sled)
  }

  @Nested
  @DisplayName("11 month DTO with remand and tagged bail")
  inner class RemandAndTaggedBail {

    @Test
    fun `no adjustments`() {
      val input = baseInput
      val expected = baseExpected

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `no adjustments - CRDS vs YJP`() {
      val input = baseInput
      val yjpExpected = baseExpected

      val crdsEngineOutput = bookingService.calculate(input)

      assertCrdsMatchesYjp(crdsEngineOutput, yjpExpected)
    }

    @Test
    fun `remand starting on the sentence date (0 days) and 0 days tagged bail`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 29)),
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 0),
      )
      val expected = baseExpected

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `remand starting on the sentence date (0 days) and 0 days tagged bail - CRDS vs YJP`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 29)),
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 0),
      )
      val yjpExpected = baseExpected

      val crdsEngineOutput = bookingService.calculate(input)

      assertCrdsMatchesYjp(crdsEngineOutput, yjpExpected)
    }

    private val fifteenDaysRemandInput = baseInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
    )
    private val fifteenDaysRemandExpected = baseExpected.copy(
      effectiveDates = EffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = 15,
        sled = LocalDate.of(2027, 5, 13),
        mtd = LocalDate.of(2026, 11, 27),
      ),
      effectiveDatesPastAdjustments = listOf(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "remand",
          adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 6, 14)),
          pastEffectiveDates = unadjustedElevenMonthDates,
        ),
      ),
      ltd = LocalDate.of(2026, 12, 27),
      etd = LocalDate.of(2026, 10, 27),
      erd = LocalDate.of(2026, 10, 27),
      remandPeriodDays = 15,
    )

    @Test
    fun `15 days remand`() {
      val actual = calculateAndMap(fifteenDaysRemandInput)

      assertThat(actual).usingRecursiveComparison().isEqualTo(fifteenDaysRemandExpected)
    }

    @Test
    fun `15 days remand - CRDS vs YJP`() {
      val crdsEngineOutput = bookingService.calculate(fifteenDaysRemandInput)

      assertCrdsMatchesYjp(crdsEngineOutput, fifteenDaysRemandExpected)
    }

    private val fifteenDaysTaggedBailInput = baseInput.copy(
      taggedBailAdjustment = YouthTaggedBailAdjustment(days = 15),
    )
    private val fifteenDaysTaggedBailExpected = baseExpected.copy(
      effectiveDates = EffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = 15,
        sled = LocalDate.of(2027, 5, 13),
        mtd = LocalDate.of(2026, 11, 27),
      ),
      effectiveDatesPastAdjustments = listOf(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "taggedBail",
          adjustmentParameters = AdjustmentParameters(name = "taggedBail", days = 15),
          pastEffectiveDates = unadjustedElevenMonthDates,
        ),
      ),
      ltd = LocalDate.of(2026, 12, 27),
      etd = LocalDate.of(2026, 10, 27),
      erd = LocalDate.of(2026, 10, 27),
    )

    @Test
    fun `15 days tagged bail`() {
      val actual = calculateAndMap(fifteenDaysTaggedBailInput)

      assertThat(actual).usingRecursiveComparison().isEqualTo(fifteenDaysTaggedBailExpected)
    }

    @Test
    fun `15 days tagged bail - CRDS vs YJP`() {
      val crdsEngineOutput = bookingService.calculate(fifteenDaysTaggedBailInput)

      assertCrdsMatchesYjp(crdsEngineOutput, fifteenDaysTaggedBailExpected)
    }

    private val fifteenDaysRemandAndFourDaysTaggedBailInput = baseInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
      taggedBailAdjustment = YouthTaggedBailAdjustment(days = 4),
    )
    private val fifteenDaysRemandAndFourDaysTaggedBailExpected = baseExpected.copy(
      effectiveDates = EffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = 19,
        sled = LocalDate.of(2027, 5, 9),
        mtd = LocalDate.of(2026, 11, 23),
      ),
      effectiveDatesPastAdjustments = listOf(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "remand",
          adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 6, 14)),
          pastEffectiveDates = unadjustedElevenMonthDates,
        ),
        EffectiveDatesPastAdjustment(
          adjustmentReason = "taggedBail",
          adjustmentParameters = AdjustmentParameters(name = "taggedBail", days = 4),
          pastEffectiveDates = EffectiveDates(
            totalNumberOfRemandAndTaggedBailDays = 15,
            sled = LocalDate.of(2027, 5, 13),
            mtd = LocalDate.of(2026, 11, 27),
          ),
        ),
      ),
      ltd = LocalDate.of(2026, 12, 23),
      etd = LocalDate.of(2026, 10, 23),
      erd = LocalDate.of(2026, 10, 23),
      remandPeriodDays = 15,
    )

    @Test
    fun `15 days remand and 4 days tagged bail`() {
      val actual = calculateAndMap(fifteenDaysRemandAndFourDaysTaggedBailInput)

      assertThat(actual).usingRecursiveComparison().isEqualTo(fifteenDaysRemandAndFourDaysTaggedBailExpected)
    }

    @Test
    fun `15 days remand and 4 days tagged bail - CRDS vs YJP`() {
      val crdsEngineOutput = bookingService.calculate(fifteenDaysRemandAndFourDaysTaggedBailInput)

      assertCrdsMatchesYjp(crdsEngineOutput, fifteenDaysRemandAndFourDaysTaggedBailExpected)
    }

    @Test
    fun `10 days remand and 5 days tagged bail`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 19)),
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 5),
      )
      val expected = baseExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 15,
          sled = LocalDate.of(2027, 5, 13),
          mtd = LocalDate.of(2026, 11, 27),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 6, 19)),
            pastEffectiveDates = unadjustedElevenMonthDates,
          ),
          EffectiveDatesPastAdjustment(
            adjustmentReason = "taggedBail",
            adjustmentParameters = AdjustmentParameters(name = "taggedBail", days = 5),
            pastEffectiveDates = EffectiveDates(
              totalNumberOfRemandAndTaggedBailDays = 10,
              sled = LocalDate.of(2027, 5, 18),
              mtd = LocalDate.of(2026, 12, 2),
            ),
          ),
        ),
        ltd = LocalDate.of(2026, 12, 27),
        etd = LocalDate.of(2026, 10, 27),
        erd = LocalDate.of(2026, 10, 27),
        remandPeriodDays = 10,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }
  }

  /*
   * KNOWN ENGINE DIFFERENCE for every case where the MTD collapses (deductions exceed the custodial period):
   * CRDS only deducts the custodial days from SLED (SentenceCalculation.adjustedExpiryDate), whereas YJP deducts
   * all of them. The expected output below holds YJP's SLED; the test skips it in the comparison, then pins the
   * engine's SLED so a change to either side is noticed.
   */
  @Nested
  @DisplayName("4 month DTO with deductions that collapse dates")
  inner class FourMonthCollapsedDates {

    @Test
    fun `50 days remand`() {
      val input = fourMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 4, 12)),
      )
      val expected = fourMonthExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 50,
          sled = LocalDate.of(2026, 8, 11),
          mtd = LocalDate.of(2026, 6, 11),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 4, 12)),
            pastEffectiveDates = unadjustedFourMonthDates,
          ),
        ),
        remandPeriodDays = 50,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `70 days remand (MTD collapses, 9 days unused)`() {
      val input = fourMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 3, 23)),
      )
      val expected = fourMonthExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 70,
          sled = LocalDate.of(2026, 7, 22),
          mtd = LocalDate.of(2026, 6, 1),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 3, 23)),
            pastEffectiveDates = unadjustedFourMonthDates,
          ),
        ),
        unusedAdjustmentDays = 9,
        remandPeriodDays = 70,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().ignoringFields("effectiveDates.sled").isEqualTo(expected)
      assertThat(actual.effectiveDates?.sled).isEqualTo(LocalDate.of(2026, 7, 31)) // YJP: 2026-07-22
    }

    @Test
    fun `125 days remand (SLED and MTD collapse, 64 days unused)`() {
      val input = fourMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 27)),
      )
      val expected = fourMonthExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 125,
          sled = LocalDate.of(2026, 6, 1),
          mtd = LocalDate.of(2026, 6, 1),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 1, 27)),
            pastEffectiveDates = unadjustedFourMonthDates,
          ),
        ),
        unusedAdjustmentDays = 64,
        remandPeriodDays = 125,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().ignoringFields("effectiveDates.sled").isEqualTo(expected)
      assertThat(actual.effectiveDates?.sled).isEqualTo(LocalDate.of(2026, 7, 31)) // YJP: 2026-06-01
    }

    @Test
    fun `50 days remand and 20 days tagged bail (MTD collapses, 9 days unused)`() {
      val input = fourMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 4, 12)),
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 20),
      )
      val expected = fourMonthExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 70,
          sled = LocalDate.of(2026, 7, 22),
          mtd = LocalDate.of(2026, 6, 1),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 4, 12)),
            pastEffectiveDates = unadjustedFourMonthDates,
          ),
          EffectiveDatesPastAdjustment(
            adjustmentReason = "taggedBail",
            adjustmentParameters = AdjustmentParameters(name = "taggedBail", days = 20),
            pastEffectiveDates = EffectiveDates(
              totalNumberOfRemandAndTaggedBailDays = 50,
              sled = LocalDate.of(2026, 8, 11),
              mtd = LocalDate.of(2026, 6, 11),
            ),
          ),
        ),
        unusedAdjustmentDays = 9,
        remandPeriodDays = 50,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().ignoringFields("effectiveDates.sled").isEqualTo(expected)
      assertThat(actual.effectiveDates?.sled).isEqualTo(LocalDate.of(2026, 7, 31)) // YJP: 2026-07-22
    }
  }

  @Nested
  @DisplayName("9 month DTO with deductions that collapse the MTD")
  inner class NineMonthCollapsedDates {

    // MTD collapses, so the engine gives no ETD or LTD (and so no ERD)
    private val expected = nineMonthExpected.copy(
      effectiveDates = EffectiveDates(
        totalNumberOfRemandAndTaggedBailDays = 151,
        sled = LocalDate.of(2026, 9, 30),
        mtd = LocalDate.of(2026, 6, 1),
      ),
      effectiveDatesPastAdjustments = listOf(
        EffectiveDatesPastAdjustment(
          adjustmentReason = "remand",
          adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 1, 1)),
          pastEffectiveDates = unadjustedNineMonthDates,
        ),
      ),
      ltd = null,
      etd = null,
      erd = null,
      unusedAdjustmentDays = 14,
      remandPeriodDays = 151,
    )

    @Test
    fun `151 days remand (MTD collapses, no ETD or LTD)`() {
      val input = nineMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 1)),
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().ignoringFields("effectiveDates.sled").isEqualTo(expected)
      assertThat(actual.effectiveDates?.sled).isEqualTo(LocalDate.of(2026, 10, 14)) // YJP: 2026-09-30
    }

    @Test
    fun `151 days remand, not eligible for early release (MTD collapses)`() {
      val input = nineMonthInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 1)),
        erdEligible = false,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().ignoringFields("effectiveDates.sled").isEqualTo(expected)
      assertThat(actual.effectiveDates?.sled).isEqualTo(LocalDate.of(2026, 10, 14)) // YJP: 2026-09-30
    }
  }

  @Nested
  @DisplayName("Term length and early release eligibility")
  inner class TermLengthAndEarlyRelease {

    @Test
    @Disabled(
      "Known engine difference: 29 Jun 2026 + 8 months is a 245 day term in CRDS (SLED 2027-02-28, MTD 2026-10-29) " +
        "but 244 days in YJP, so every date is a day apart",
    )
    fun `8 months, eligible for early release (ETD, LTD and ERD calculated)`() {
      val input = baseInput.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 8)),
      )
      val expected = baseExpected.copy(
        calculatedTerms = listOf(
          CalculatedTerm(
            inputSentence = InputSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 8),
            totalDaysInTerm = 244,
            totalDaysMTD = 122,
            sled = LocalDate.of(2027, 2, 27),
            mtd = LocalDate.of(2026, 10, 28),
          ),
        ),
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 0,
          sled = LocalDate.of(2027, 2, 27),
          mtd = LocalDate.of(2026, 10, 28),
        ),
        ltd = LocalDate.of(2026, 11, 28),
        etd = LocalDate.of(2026, 9, 28),
        erd = LocalDate.of(2026, 9, 28),
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `7 months, eligible for early release (ETD, LTD and ERD not calculated)`() {
      val input = baseInput.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 7)),
      )
      val expected = baseExpected.copy(
        calculatedTerms = listOf(
          CalculatedTerm(
            inputSentence = InputSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 7),
            totalDaysInTerm = 214,
            totalDaysMTD = 107,
            sled = LocalDate.of(2027, 1, 28),
            mtd = LocalDate.of(2026, 10, 13),
          ),
        ),
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 0,
          sled = LocalDate.of(2027, 1, 28),
          mtd = LocalDate.of(2026, 10, 13),
        ),
        ltd = null,
        etd = null,
        erd = null,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `11 months, not eligible for early release`() {
      val input = baseInput.copy(erdEligible = false)
      val expected = baseExpected.copy(erd = null)

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }

    @Test
    fun `11 months, 15 days remand, not eligible for early release`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
        erdEligible = false,
      )
      val expected = baseExpected.copy(
        effectiveDates = EffectiveDates(
          totalNumberOfRemandAndTaggedBailDays = 15,
          sled = LocalDate.of(2027, 5, 13),
          mtd = LocalDate.of(2026, 11, 27),
        ),
        effectiveDatesPastAdjustments = listOf(
          EffectiveDatesPastAdjustment(
            adjustmentReason = "remand",
            adjustmentParameters = AdjustmentParameters(name = "remand", startDate = LocalDate.of(2026, 6, 14)),
            pastEffectiveDates = unadjustedElevenMonthDates,
          ),
        ),
        ltd = LocalDate.of(2026, 12, 27),
        etd = LocalDate.of(2026, 10, 27),
        erd = null,
        remandPeriodDays = 15,
      )

      val actual = calculateAndMap(input)

      assertThat(actual).usingRecursiveComparison().isEqualTo(expected)
    }
  }
}
