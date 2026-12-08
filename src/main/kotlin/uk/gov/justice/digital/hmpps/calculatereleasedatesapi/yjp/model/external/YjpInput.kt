package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

/**
 * YJP API's POST /calculations body (yjb-platform packages/shared-types/schemas.ts,
 * inputSentencesSchema)
 */
data class YjpInput(
  val offenderName: String? = null,
  val dateOfBirth: LocalDate = LocalDate.of(2020, 12, 8), //hardcoded value doesn't exist yet
  val remandAdjustment: YouthRemandAdjustment? = null,
  val taggedBailAdjustment: YouthTaggedBailAdjustment? = null,
  val erdEligible: Boolean? = null,
  val inputIndividualSentences: List<YouthDtoSentence> = emptyList(),
)

data class YouthRemandAdjustment(
  val name: String? = "remand",
  @param:Schema(description = "First day on remand. Remand runs to the day before the first sentence date, as in the YJP API.")
  val startDate: LocalDate,
)

data class YouthTaggedBailAdjustment(
  val name: String? = "taggedBail",
  val days: Int,
)

data class YouthDtoSentence(
  val from: LocalDate,
  val durationMonths: Int,
  @param:Schema(description = "0-based index of an earlier DTO in inputIndividualSentences that this one is consecutive to. Null means not consecutive.")
  val consecutiveToIndex: Int? = null, //not sure if we want to implement consecutive like this keep for now
)
