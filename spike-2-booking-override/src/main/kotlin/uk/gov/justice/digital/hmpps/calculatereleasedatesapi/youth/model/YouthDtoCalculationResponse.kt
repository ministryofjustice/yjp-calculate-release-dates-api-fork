package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

// TODO(youth): add the YJP metadata (dayOfWeek, SLED/MTD status, explanation wording),
//  effectiveDatesPastAdjustments and unusedAdjustmentDays. Out of scope for spike 2.

/** The shape of the YJP API's response, reduced to dates and transfer statuses. */
data class YouthDtoCalculationResponse(
  @param:Schema(description = "One entry per engine sentence. Consecutive DTOs are combined by the engine into one entry.")
  val calculatedTerms: List<YouthCalculatedTerm>,
  val effectiveDates: YouthEffectiveDates,
  val etd: YouthTransferDate,
  val ltd: YouthTransferDate,
  @param:Schema(description = "Not produced by the engine. The ETD when erdEligible, otherwise not_eligible (YJP API rule).")
  val erd: YouthTransferDate,
  val remandPeriodDays: Int,
)

data class YouthCalculatedTerm(
  val sentencedAt: LocalDate,
  val totalDaysInTerm: Int,
  val totalDaysMTD: Int,
  @param:Schema(description = "Sentence expiry before deductions")
  val sled: YouthDate,
  @param:Schema(description = "Mid-term date before deductions")
  val mtd: YouthDate,
)

data class YouthEffectiveDates(
  val totalNumberOfRemandAndTaggedBailDays: Int,
  @param:Schema(description = "Final sentence and licence expiry date. The engine calls this SED for a DTO.")
  val sled: YouthDate,
  @param:Schema(description = "Final mid-term date")
  val mtd: YouthDate,
)

data class YouthDate(val data: LocalDate)

data class YouthTransferDate(
  @param:Schema(description = "Null when not calculated or not eligible. The YJP API returns 0 instead.")
  val data: LocalDate?,
  val metadata: YouthTransferMetadata,
)

data class YouthTransferMetadata(
  @param:Schema(allowableValues = ["1_month", "2_months", "not_calculated", "not_eligible"])
  val status: String,
)

data class YouthValidationErrorResponse(val errors: List<YouthValidationError>)

data class YouthValidationError(
  val path: String,
  val message: String,
)
