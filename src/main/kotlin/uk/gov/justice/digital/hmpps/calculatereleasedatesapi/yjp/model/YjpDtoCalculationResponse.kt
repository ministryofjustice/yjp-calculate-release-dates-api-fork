package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

// TODO(yjp): unusedAdjustmentDays, TUSED, and real pastEffectiveDates in effectiveDatesPastAdjustments.

/** The shape of the YJP API's response: dates, with the YJP metadata (day of the week, status, message). */
data class YjpDtoCalculationResponse(
  @param:Schema(description = "One entry per engine sentence. Consecutive DTOs are combined by the engine into one entry.")
  val calculatedTerms: List<YjpCalculatedTerm>,
  val effectiveDates: YjpEffectiveDates,
  @param:Schema(description = "One record per adjustment in the request, remand first. pastEffectiveDates is a 1970-01-01 placeholder for now.")
  val effectiveDatesPastAdjustments: List<YjpRecordOfAdjustment>,
  val etd: YjpTransferDate,
  val ltd: YjpTransferDate,
  @param:Schema(description = "Not produced by the engine. The ETD when erdEligible, otherwise not_eligible (YJP API rule).")
  val erd: YjpTransferDate,
  val remandPeriodDays: Int,
)

data class YjpCalculatedTerm(
  @param:Schema(description = "The input sentence this term starts from. For consecutive DTOs combined into one term, the first in the chain.")
  val inputSentence: YjpInputSentence,
  val sentencedAt: LocalDate,
  val totalDaysInTerm: Int,
  val totalDaysMTD: Int,
  @param:Schema(description = "Sentence expiry before deductions")
  val sled: YjpTermDate,
  @param:Schema(description = "Mid-term date before deductions")
  val mtd: YjpTermDate,
)

data class YjpEffectiveDates(
  val totalNumberOfRemandAndTaggedBailDays: Int,
  @param:Schema(description = "Final sentence and licence expiry date. The engine calls this SED for a DTO.")
  val sled: YjpFinalDate,
  @param:Schema(description = "Final mid-term date")
  val mtd: YjpFinalDate,
)

/** An input sentence, echoed back (YJP InputIndividualSentence). */
data class YjpInputSentence(val from: LocalDate, val durationMonths: Int)

/** An adjustment, with the effective dates before it was applied (YJP RecordOfAdjustment). */
data class YjpRecordOfAdjustment(
  @param:Schema(allowableValues = ["remand", "taggedBail"])
  val adjustmentReason: String,
  val adjustmentParameters: YjpAdjustmentParameters,
  @param:Schema(description = "Placeholder: every date is 1970-01-01 until this is calculated")
  val pastEffectiveDates: YjpEffectiveDates,
)

/** The adjustment as sent in the request: remand has a startDate, tagged bail has days. */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class YjpAdjustmentParameters(
  val name: String,
  val startDate: LocalDate? = null,
  val days: Int? = null,
)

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
