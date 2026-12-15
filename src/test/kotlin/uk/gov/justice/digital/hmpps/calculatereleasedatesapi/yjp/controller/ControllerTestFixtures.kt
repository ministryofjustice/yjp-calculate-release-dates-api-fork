package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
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
  val sed: String,              // corresponds to effectiveDates.sled.data
  val etd: String? = null,
  val ltd: String? = null,
  val esed: String? = null      // corresponds to effectiveDatesPastAdjustments.pastEffectiveDates.sled.data if it exists
)
/*
object noremandSingleDTO {
    input
    option
}

object remandSingleDTO {
    input
    option
}


object rtaggedBailSingleDTO {
    input
    option
}

object bothBailSingleDTO {
    input
    option
}
*/


object ControllerTestFixtures {

  fun baseYjpInput(
    sentenceFrom: LocalDate = LocalDate.of(2026, 6, 29),
    durationMonths: Int = 11,
  ) = YjpInput(
    offenderName = "Test Offender",
    dateOfBirth = LocalDate.of(2020, 12, 8),
    erdEligible = true,
    inputIndividualSentences = listOf(
      YouthDtoSentence(from = sentenceFrom, durationMonths = durationMonths),
    ),
  )

  object Adjustments {
    private val base = baseYjpInput()

    val noAdjustments = YjpTestCase(
      printAs = "yjp-no-adjustments",
      input = base,
      expected = ExpectedDates(
        mtd = "2026-12-12",
        sed = "2027-05-28",
        etd = "2026-11-12",
        ltd = "2027-01-12",
        esed = "2027-05-28",
      ),
    )

    val remandOnly = YjpTestCase(
      printAs = "yjp-remand-only",
      input = base.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
      ),
      expected = ExpectedDates(
        mtd = "2026-11-27",
        sed = "2027-05-13", 
        etd = "2026-10-27",
        ltd = "2026-12-27",
        esed = "2027-05-28",
      ),
    )

    val taggedBailOnly = YjpTestCase(
      printAs = "yjp-tagged-bail-only",
      input = base.copy(
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 15),
      ),
      expected = ExpectedDates(
        mtd = "2026-11-27",
        sed = "2027-05-13",
        etd = "2026-10-27",
        ltd = "2026-12-27",
        esed = "2027-05-28",
      ),
    )

    val combinedRemandAndTaggedBail = YjpTestCase(
      printAs = "yjp-combined-remand-and-tagged-bail",
      input = base.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 4),
      ),
      expected = ExpectedDates(
        mtd = "2026-11-23",
        sed = "2027-05-09",
        etd = "2026-10-23",
        ltd = "2026-12-23",
        esed = "2027-05-28",
      ),
    )
  }

  object TermBoundariesAndEarlyRelease {
    private val base = baseYjpInput()

    val sevenMonthsNoEarlyRelease = YjpTestCase(
      printAs = "yjp-7-months-no-early-release",
      input = base.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 7)),
      ),
      expected = ExpectedDates(
        mtd = "2026-10-13",
        sed = "2027-01-28",
      ),
    )

    val eightMonthsWithEarlyRelease = YjpTestCase(
      printAs = "yjp-8-months-with-early-release",
      input = base.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 8)),
      ),
      expected = ExpectedDates(
        mtd = "2026-10-29",
        sed = "2027-02-28",
        etd = "2026-09-29",
        ltd = "2026-11-29",
        esed = "2027-02-28",
      ),
    )

    val elevenMonthsNotErdEligible = YjpTestCase(
      printAs = "yjp-11-months-not-erd-eligible",
      input = base.copy(
        erdEligible = false,
      ),
      expected = ExpectedDates(
        mtd = "2026-12-12",
        sed = "2027-05-28",
        etd = "2026-11-12",
        ltd = "2027-01-12",
      ),
    )
  }

  object CollapsedDates {
    private val base = baseYjpInput(
      sentenceFrom = LocalDate.of(2026, 6, 1),
      durationMonths = 4,
    )

    val mtdCollapsed = YjpTestCase(
      printAs = "yjp-mtd-collapsed",
      input = base.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 3, 23)), // 70 days
      ),
      expected = ExpectedDates(
        mtd = "2026-06-01",
        sed = "2026-07-31",
      ),
    )

    val mtdAndSedCollapsed = YjpTestCase(
      printAs = "yjp-mtd-and-sed-collapsed",
      input = base.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 27)), // 125 days
      ),
      expected = ExpectedDates(
        mtd = "2026-06-01",
        sed = "2026-07-31",
      ),
    )

    val nineMonthsMtdCollapsed = YjpTestCase(
      printAs = "yjp-9-months-mtd-collapsed",
      input = base.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 1)), // 151 days
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 9)),
      ),
      expected = ExpectedDates(
        mtd = "2026-06-01",
        sed = "2026-10-14",
      ),
    )
  }
}
