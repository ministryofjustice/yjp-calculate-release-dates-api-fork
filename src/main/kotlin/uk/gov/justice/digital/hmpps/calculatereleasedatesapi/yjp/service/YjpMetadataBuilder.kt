package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpFinalDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpFinalDateMetadata
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTermDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTermDateMetadata
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTransferDate
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTransferMetadata
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit.DAYS
import java.util.Locale

/**
 * Builds the YJP API's `metadata` (day of the week, status and message) around dates the engine has calculated.
 *
 * The wording is copied from the YJP API (yjb-platform apps/api/services/sentenceCalculator/helpers/dateObjects.ts),
 * including its leading/trailing spaces and spelling, so the response matches it exactly. Only the wording and the
 * statuses are worked out here; every date comes from the engine.
 */
object YjpMetadataBuilder {

  // Final (effective) date statuses: YJP shared-types final-dates-status.ts
  const val NOT_APPLIED = "no-adjustments-applied"
  const val APPLIED = "applied"
  const val COLLAPSED = "collapsed"
  const val COLLAPSED_UNUSED = "collapsed-unused"

  private val TRANSFER_MESSAGES = mapOf(
    YjpResultTranslator.NOT_CALCULATED to "Not applicable for DTOs with terms less than 8 months",
    YjpResultTranslator.ONE_MONTH to "1 month away from the MTD for DTOs with terms from 8 to 18 months",
    YjpResultTranslator.TWO_MONTHS to "2 months away from the MTD for DTOs with terms over 18 months",
    YjpResultTranslator.NOT_ELIGIBLE to "Not eligible for early release",
  )

  // YJP formatUkDate: date-fns 'd MMMM yyyy', e.g. "29 June 2026"
  private val UK_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

  fun dayOfWeek(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)

  fun ukDate(date: LocalDate): String = UK_DATE.format(date)

  // YJP pluralise: "1 day", "2 days"
  fun pluralise(count: Int, word: String): String = if (count == 1) "$count $word" else "$count ${word}s"

  /** A calculated term's SLED or MTD (YJP buildTermDatesObj). */
  fun termDate(date: LocalDate, daysFromSentenceStart: Int, sentenceStart: LocalDate, isMtd: Boolean): YjpTermDate {
    val custodialPeriod = if (isMtd) " (custodial period)" else ""
    return YjpTermDate(
      data = date,
      metadata = YjpTermDateMetadata(
        dayOfWeek = dayOfWeek(date),
        message = "${pluralise(daysFromSentenceStart, "day")}$custodialPeriod from the beginning of the sentence (${ukDate(sentenceStart)})",
      ),
    )
  }

  /**
   * ETD, LTD or ERD (YJP buildTransferDatesObj). The YJP API gives a day of the week only when the status isn't
   * not_calculated and there is a date, so an uncalculated or ineligible date has none.
   */
  fun transferDate(date: LocalDate?, status: String): YjpTransferDate = YjpTransferDate(
    data = date,
    metadata = YjpTransferMetadata(
      status = status,
      message = requireNotNull(TRANSFER_MESSAGES[status]) { "No YJP message for transfer status $status" },
      dayOfWeek = date?.takeIf { status != YjpResultTranslator.NOT_CALCULATED }?.let(::dayOfWeek),
    ),
  )

  /** The effective SLED or MTD (YJP buildfinalDatesObj), with the status worked out by [adjustmentOutcome]. */
  fun finalDate(date: LocalDate, outcome: FieldOutcome, unadjustedDate: LocalDate, totalDays: Int, unusedDays: Int): YjpFinalDate {
    val message = when (outcome) {
      FieldOutcome.NOT_APPLIED -> " No adjustments applied"
      FieldOutcome.APPLIED -> "${ukDate(unadjustedDate)} minus ${pluralise(totalDays, "day")}"
      FieldOutcome.COLLAPSED ->
        if (unusedDays > 0) {
          "Date was collapsed to sentence date, with ${pluralise(unusedDays, "unused day")} "
        } else {
          "Date was collapsed to sentence date, due to remand/tagged bail bigger then sentence period"
        }
    }
    val status = when (outcome) {
      FieldOutcome.NOT_APPLIED -> NOT_APPLIED
      FieldOutcome.APPLIED -> APPLIED
      FieldOutcome.COLLAPSED -> if (unusedDays > 0) COLLAPSED_UNUSED else COLLAPSED
    }
    return YjpFinalDate(date, YjpFinalDateMetadata(dayOfWeek = dayOfWeek(date), status = status, message = message))
  }

  enum class FieldOutcome { NOT_APPLIED, APPLIED, COLLAPSED }

  data class AdjustmentOutcome(val sled: FieldOutcome, val mtd: FieldOutcome, val unusedAdjustmentDays: Int)

  /**
   * Which status each effective date gets, following the YJP API's adjustCalculation (lib.ts) step by step:
   * remand first, then tagged bail, each only when it has more than 0 days.
   *
   * At each step a date "collapses" when the step's days are at least its remaining budget (calendar days from the
   * sentence start to the current date, inclusive). A collapsed date's budget becomes 1. The status is the one from
   * the last step. Unused days are recorded only when the MTD collapses, and later steps overwrite them.
   *
   * This decides wording only; the dates themselves come from the engine.
   */
  fun adjustmentOutcome(
    sentenceStart: LocalDate,
    unadjustedSled: LocalDate,
    unadjustedMtd: LocalDate,
    remandDays: Int,
    taggedBailDays: Int,
  ): AdjustmentOutcome {
    var sledBudget = DAYS.between(sentenceStart, unadjustedSled).toInt() + 1
    var mtdBudget = DAYS.between(sentenceStart, unadjustedMtd).toInt() + 1
    var sled = FieldOutcome.NOT_APPLIED
    var mtd = FieldOutcome.NOT_APPLIED
    var unused = 0

    listOf(remandDays, taggedBailDays).filter { it > 0 }.forEach { days ->
      val sledCollapses = days >= sledBudget
      val mtdCollapses = days >= mtdBudget
      if (mtdCollapses) unused = maxOf(0, days - mtdBudget)
      sled = if (sledCollapses) FieldOutcome.COLLAPSED else FieldOutcome.APPLIED
      mtd = if (mtdCollapses) FieldOutcome.COLLAPSED else FieldOutcome.APPLIED
      sledBudget = if (sledCollapses) 1 else sledBudget - days
      mtdBudget = if (mtdCollapses) 1 else mtdBudget - days
    }
    return AdjustmentOutcome(sled, mtd, unused)
  }
}
