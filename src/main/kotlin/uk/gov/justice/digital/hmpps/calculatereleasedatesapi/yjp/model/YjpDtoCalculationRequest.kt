package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

/**
 * A superset of the YJP API's POST /calculations body (yjb-platform packages/shared-types/schemas.ts,
 * inputSentencesSchema), plus dateOfBirth and consecutiveToIndex.
 *
 * Fields the validator must report on are nullable, so a missing value gives a 400 {errors} response
 * rather than a deserialisation failure.
 */
data class YjpDtoCalculationRequest(
  @param:Schema(description = "Accepted for compatibility with the YJP API. Never used or stored.")
  val offenderName: String? = null,
  @param:Schema(description = "The child's date of birth. Required by the engine; it doesn't change DTO dates.")
  val dateOfBirth: LocalDate? = null,
  val remandAdjustment: YjpRemandAdjustment? = null,
  val taggedBailAdjustment: YjpTaggedBailAdjustment? = null,
  val erdEligible: Boolean? = null,
  val inputIndividualSentences: List<YjpDtoSentence> = emptyList(),
)

data class YjpRemandAdjustment(
  val name: String? = "remand",
  @param:Schema(description = "First day on remand. Remand runs to the day before the first sentence date, as in the YJP API.")
  val startDate: LocalDate,
)

data class YjpTaggedBailAdjustment(
  val name: String? = "taggedBail",
  val days: Int,
)

data class YjpDtoSentence(
  val from: LocalDate,
  val durationMonths: Int,
  @param:Schema(description = "0-based index of an earlier DTO in inputIndividualSentences that this one is consecutive to. Null means not consecutive.")
  val consecutiveToIndex: Int? = null,
)
