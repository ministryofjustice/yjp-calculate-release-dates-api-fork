package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

data class YjpOutput(
  @param:Schema(description = "Sentence and Licence Expiry Date (mapped from SED)")
  val sled: LocalDate?,
  @param:Schema(description = "Sentence and Licence Expiry Date prior to adjustments (mapped from ESED)")
  val sledPreAdjustment: LocalDate?,
  @param:Schema(description = "Mid-term release date (mapped from MTD)")
  val mtd: LocalDate?,
  @param:Schema(description = "Early transfer date (mapped from ETD)")
  val etd: LocalDate?,
  @param:Schema(description = "Late transfer date (mapped from LTD)")
  val ltd: LocalDate?,
)
