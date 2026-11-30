package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model

import io.swagger.v3.oas.annotations.media.Schema
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationMessage
import java.time.LocalDate

// SPIKE: a YJP-like request. Shape mirrors yjb-platform packages/shared-types/schemas.ts
// (inputSentencesSchema), plus dateOfBirth (the engine needs it) and an optional
// consecutiveToIndex for Part 2 (DTO after DTO).
data class YouthDtoCalculationRequest(
  val offenderName: String,
  val dateOfBirth: LocalDate,
  val remandAdjustment: YouthRemandAdjustment? = null,
  val taggedBailAdjustment: YouthTaggedBailAdjustment? = null,
  val erdEligible: Boolean,
  val inputIndividualSentences: List<YouthDtoSentence>,
)

data class YouthRemandAdjustment(
  @param:Schema(description = "First day on remand. Remand is taken to run to the day before the first sentence date, as in the YJP API.")
  val startDate: LocalDate,
)

data class YouthTaggedBailAdjustment(val days: Int)

data class YouthDtoSentence(
  val from: LocalDate,
  val durationMonths: Int,
  @param:Schema(description = "Index (0-based) into inputIndividualSentences of the DTO this one is consecutive to. Null means not consecutive.")
  val consecutiveToIndex: Int? = null,
)

data class YouthDtoDate(
  val date: LocalDate?,
  val status: String,
)

data class YouthDtoCalculationResponse(
  val sled: LocalDate?,
  val mtd: LocalDate?,
  val etd: YouthDtoDate,
  val ltd: YouthDtoDate,
  @param:Schema(description = "Not produced by the CRDS engine. Derived here from ETD and erdEligible, copying the YJP API rule.")
  val erd: YouthDtoDate,
  val remandDays: Int,
  val engineDates: Map<ReleaseDateType, LocalDate>,
  val validationMessages: List<ValidationMessage> = emptyList(),
)
