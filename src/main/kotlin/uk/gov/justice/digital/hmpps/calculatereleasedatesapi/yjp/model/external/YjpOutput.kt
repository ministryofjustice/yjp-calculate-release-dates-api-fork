package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external

import java.time.LocalDate

data class YjpOutput(
  val calculatedTerms: List<CalculatedTerm>? = null,
  val effectiveDates: EffectiveDates? = null,
  val effectiveDatesPastAdjustments: List<EffectiveDatesPastAdjustment>? = null,
  val ltd: LocalDate? = null, 
  val etd: LocalDate? = null,
  val erd: LocalDate? = null,
  val unusedAdjustmentDays: Int? = null,
  val remandPeriodDays: Int? = null,
)

data class CalculatedTerm(
  val inputSentence: InputSentence? = null,
  val totalDaysInTerm: Int? = null,
  val totalDaysMTD: Int? = null,
  val sled: LocalDate? = null,
  val mtd: LocalDate? = null,
)

data class InputSentence(
  val from: LocalDate? = null,
  val durationMonths: Int? = null,
)

data class EffectiveDates(
  val totalNumberOfRemandAndTaggedBailDays: Int? = null,
  val sled: LocalDate? = null,
  val mtd: LocalDate? = null,
  val tused: LocalDate? = null,
)

data class EffectiveDatesPastAdjustment(
  val adjustmentReason: String? = null,
  val adjustmentParameters: AdjustmentParameters? = null,
  val pastEffectiveDates: EffectiveDates? = null,
)

data class AdjustmentParameters(
  val name: String? = null,
  val startDate: LocalDate? = null,
  val days: Int? = null,
)
