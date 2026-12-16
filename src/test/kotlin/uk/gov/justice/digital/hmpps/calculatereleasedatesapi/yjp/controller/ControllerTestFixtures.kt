package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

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

data class YjpTestCase(
  val printAs: String,
  val input: YjpInput,
  val expected: ExpectedDates,
)

data class ExpectedDates(
  val mtd: String,
  // corresponds to effectiveDates.sled.data
  val sed: String,
  val etd: String? = null,
  val ltd: String? = null,
  // corresponds to effectiveDatesPastAdjustments.pastEffectiveDates.sled.data if it exists
  val esed: String? = null,
)

fun baseInput(
  offenderName: String = "Test Child",
  dateOfBirth: LocalDate = LocalDate.of(2020, 12, 8),
  erdEligible: Boolean = true,
  inputIndividualSentences: List<YouthDtoSentence> = listOf(
    YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11),
  ),
  // remandAdjustment: YouthRemandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
  // taggedBailAdjustment: YouthTaggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
) = YjpInput(
  offenderName = offenderName,
  dateOfBirth = dateOfBirth,
  erdEligible = erdEligible, // Changed from hardcoded 'true' so the parameter works
  inputIndividualSentences = inputIndividualSentences,
)

object ControllerTestFixtures {
  val defaultInput = baseInput()

  fun expectedOutput(
    sled: LocalDate = LocalDate.parse("2027-05-28"), // corrspoing to SED
    mtd: LocalDate = LocalDate.parse("2026-12-12"),
    etd: LocalDate? = LocalDate.parse("2026-11-12"),
    ltd: LocalDate? = LocalDate.parse("2027-01-12"),
    pastEffectiveDateSled: LocalDate? = LocalDate.parse("2027-05-28"), // corresponds to ESED
  ) : YjpOutput = YjpOutput(
    calculatedTerms = listOf(
      CalculatedTerm(
        inputSentence = InputSentence(
          defaultInput.inputIndividualSentences.first().from,
          defaultInput.inputIndividualSentences.first().durationMonths,
        ),
        sled = sled,
        mtd = mtd,
      ),
    ),
    etd = etd,
    ltd = ltd,
    effectiveDatesPastAdjustments = listOf(
      EffectiveDatesPastAdjustment(
        pastEffectiveDates = EffectiveDates(
          sled = pastEffectiveDateSled,
          // mtd = LocalDate.parse("2026-12-12"), //past adjustment maybe doesnt exist
        ),
      ),
    ),
  )

  object Adjustments {
    val noAdjustmentsInput: YjpInput = defaultInput
    val noAdjustmentsExpected: YjpOutput = expectedOutput()

    // printAs = "yjp-no-adjustments",
    val remandAdjustmentInput = defaultInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 29)),
      taggedBailAdjustment = YouthTaggedBailAdjustment(days = 0),
    )

    val remandAdjustmentExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-05-28"),
      mtd = LocalDate.parse("2026-12-12"),
      etd = LocalDate.parse("2026-11-22"),
      ltd = LocalDate.parse("2027-01-12"),
      pastEffectiveDateSled = LocalDate.parse("2027-05-28"),
    )

    // printAs = "yjp-remand-only",
    val remandOnlyInput: YjpInput = defaultInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
    )

    val remandOnlyExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-05-13"),
      mtd = LocalDate.parse("2026-11-27"),
      etd = LocalDate.parse("2026-10-27"),
      ltd = LocalDate.parse("2026-12-27"),
      pastEffectiveDateSled = LocalDate.parse("2027-05-28"),
    )

    // printAs = "yjp-tagged-bail-only",
    val taggedBailOnlyInput: YjpInput = defaultInput.copy(
      taggedBailAdjustment = YouthTaggedBailAdjustment(days = 15),
    )

    val taggedBailOnlyExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-05-13"),
      mtd = LocalDate.parse("2026-11-27"),
      etd = LocalDate.parse("2026-10-27"),
      ltd = LocalDate.parse("2026-12-27"),
      pastEffectiveDateSled = LocalDate.parse("2027-05-28"),
    )

    // printAs = "yjp-combined-remand-and-tagged-bail",
    val combinedRemandAndTaggedBailInput: YjpInput = defaultInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
      taggedBailAdjustment = YouthTaggedBailAdjustment(days = 4),
    )

    val combinedRemandAndTaggedBailExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-05-09"),
      mtd = LocalDate.parse("2026-11-23"),
      etd = LocalDate.parse("2026-10-23"),
      ltd = LocalDate.parse("2026-12-23"),
      pastEffectiveDateSled = LocalDate.parse("2027-05-28"),
    )
  }

  object TermBoundariesAndEarlyRelease {
    // printAs = "yjp-7-months-no-early-release",
    val sevenMonthsNoEarlyReleaseInput: YjpInput = defaultInput.copy(
      inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 7)),
    )

    val sevenMonthsNoEarlyReleaseInputExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-01-28"),
      mtd = LocalDate.parse("2026-10-13"),
      etd = null,
      ltd = null,
      pastEffectiveDateSled = null,
    )

    // printAs = "yjp-8-months-with-early-release",
    val eightMonthsWithEarlyReleaseInput: YjpInput = defaultInput.copy(
      inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 8)),
    )

    val eightMonthsWithEarlyReleaseInputExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-02-28"),
      mtd = LocalDate.parse("2026-10-29"),
      etd = LocalDate.parse("2026-09-29"),
      ltd = LocalDate.parse("2026-11-29"),
      pastEffectiveDateSled = LocalDate.parse("2027-02-28"),
    )

    // printAs = "yjp-11-months-not-erd-eligible",
    val elevenMonthsNotErdEligibleInput: YjpInput = defaultInput.copy(
      erdEligible = false,
    )

    val elevenMonthsNotErdEligibleExpected: YjpOutput = expectedOutput(
      sled = LocalDate.parse("2027-05-28"),
      mtd = LocalDate.parse("2026-12-12"),
      etd = LocalDate.parse("2026-11-12"),
      ltd = LocalDate.parse("2027-01-12"),
      pastEffectiveDateSled = null,
    )
  }

  object CollapsedDates {
    val collapseBaseInput = defaultInput.copy(
      inputIndividualSentences = listOf(
        YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 4),
      ),
    )

    // printAs = "yjp-mtd-collapsed",
    val mtdCollapsedInput = collapseBaseInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 3, 23)), // 70 days
    )

    val mtdCollapsedExpected = expectedOutput(
      sled = LocalDate.parse("2026-07-31"),
      mtd = LocalDate.parse("2026-06-01"),
      etd = null,
      ltd = null,
      pastEffectiveDateSled = null,
    )

    // printAs = "yjp-mtd-and-sed-collapsed",
    val mtdAndSedCollapsedInput = collapseBaseInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 27)), // 125 days
    )

    val mtdAndSedCollapsedExpected = expectedOutput(
      sled = LocalDate.parse("2026-07-31"),
      mtd = LocalDate.parse("2026-06-01"),
      etd = null,
      ltd = null,
      pastEffectiveDateSled = null,
    )

    // printAs = "yjp-9-months-mtd-collapsed",
    val nineMonthsMtdCollapsedInput = collapseBaseInput.copy(
      remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 1)), // 151 days
      inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 9)),
    )

    val nineMonthsMtdCollapsedExpected = expectedOutput(
      sled = LocalDate.parse("2026-10-14"),
      mtd = LocalDate.parse("2026-06-01"),
      etd = null,
      ltd = null,
      pastEffectiveDateSled = null,
    )
  }
}
