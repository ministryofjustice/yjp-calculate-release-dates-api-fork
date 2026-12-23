package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

// TODO(yjp): unusedAdjustmentDays and TUSED.

data class YjpDtoCalculationResponse(
  @param:Schema(description = "Dates before adjustments. One entry per engine sentence.")
  val calculatedTerms: List<YjpCalculatedTerm>,
  @param:Schema(description = "The adjustments taken off the calculated terms to give the effective dates")
  val adjustments: YjpAdjustments,
  @param:Schema(description = "Dates after adjustments. One entry per engine sentence.")
  val effectiveDates: YjpEffectiveDates,
  val etd: YjpTransferDate,
  val ltd: YjpTransferDate,
  @param:Schema(description = "Not produced by the engine. The ETD when erdEligible, otherwise not_eligible (YJP API rule).")
  val erd: YjpTransferDate,
  @param:Schema(description = "Not calculated yet: always 0")
  val unusedAdjustmentDays: Int,
)

data class YjpCalculatedTerm(
  @param:Schema(description = "The input sentence this term starts from, echoed back.")
  val inputSentence: YjpInputSentence,
  @param:Schema(description = "Days from the sentence start to the SLED before adjustments")
  val totalDaysInTerm: Int,
  @param:Schema(description = "Days from the sentence start to the MTD before adjustments (the custodial period)")
  val totalDaysMTD: Int,
  @param:Schema(description = "Sentence expiry before adjustments")
  val sled: YjpTermDate,
  @param:Schema(description = "Mid-term date before adjustments")
  val mtd: YjpTermDate,
)

/** The adjustments applied, as calculated from the request. */
data class YjpAdjustments(
  @param:Schema(description = "Null when the request has no remand, or the remand is 0 days")
  val remand: YjpRemandPeriod?,
  @param:Schema(description = "Days of tagged bail. 0 when the request has none.")
  val taggedBailDays: Int,
)

data class YjpRemandPeriod(
  @param:Schema(description = "First day on remand, as in the request")
  val startDate: LocalDate,
  @param:Schema(description = "Last day on remand: the day before the first sentence date")
  val endDate: LocalDate,
  @param:Schema(description = "Days on remand, from startDate to endDate inclusive")
  val days: Int,
)

data class YjpEffectiveDates(
  @param:Schema(description = "Remand days plus tagged bail days")
  val totalNumberOfRemandAndTaggedBailDays: Int,
  @param:Schema(description = "Final sentence and licence expiry date. The engine calls this SED for a DTO.")
  val sled: YjpFinalDate,
  @param:Schema(description = "Final mid-term date")
  val mtd: YjpFinalDate,
  @param:Schema(name = "TUSED", description = "Not calculated yet: always null")
  @get:JsonProperty("TUSED")
  val tused: LocalDate? = null,
)

/** An input sentence, echoed back (YJP InputIndividualSentence). */
data class YjpInputSentence(val from: LocalDate, val durationMonths: Int)

/** A calculated term's date (YJP termDatesObj). */
data class YjpTermDate(val data: LocalDate, val metadata: YjpTermDateMetadata)

data class YjpTermDateMetadata(
  val dayOfWeek: String,
  @param:Schema(example = "167 days (custodial period) from the beginning of the sentence (29 June 2026)")
  val message: String,
)

/** An effective date after deductions (YJP finalDatesObj). */
data class YjpFinalDate(val data: LocalDate, val metadata: YjpFinalDateMetadata)

data class YjpFinalDateMetadata(
  val dayOfWeek: String,
  @param:Schema(allowableValues = ["no-adjustments-applied", "applied", "collapsed", "collapsed-unused"])
  val status: String,
  @param:Schema(example = "12 December 2026 minus 15 days")
  val message: String,
)

/** ETD, LTD or ERD (YJP transferDatesObj). */
data class YjpTransferDate(
  @param:Schema(description = "Null when not calculated or not eligible. The YJP API returns 0 instead.")
  val data: LocalDate?,
  val metadata: YjpTransferMetadata,
)

data class YjpTransferMetadata(
  @param:Schema(allowableValues = ["1_month", "2_months", "not_calculated", "not_eligible"])
  val status: String,
  @param:Schema(example = "1 month away from the MTD for DTOs with terms from 8 to 18 months")
  val message: String,
  @param:Schema(description = "Left out when there's no date, as in the YJP API")
  @field:JsonInclude(JsonInclude.Include.NON_NULL)
  val dayOfWeek: String? = null,
)

data class YjpValidationErrorResponse(val errors: List<YjpValidationError>)

data class YjpValidationError(
  val path: String,
  val message: String,
)
