package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpMetadataBuilder
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpMetadataBuilder.FieldOutcome.APPLIED
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpMetadataBuilder.FieldOutcome.COLLAPSED
import java.time.LocalDate

/**
 * Two remand + tagged bail cases that the E2E cases (YjpDtoE2eTest) don't cover. The expected values come from
 * running the YJP API's calculateDTOSentence (yjb-platform 0da4ad1) on a 4-month DTO from 2026-05-01
 * (unadjusted MTD 2026-07-01, SLED 2026-08-31).
 */
class YjpMetadataBuilderTest {

  private val start = LocalDate.of(2026, 5, 1)
  private val unadjustedMtd = LocalDate.of(2026, 7, 1)
  private val unadjustedSled = LocalDate.of(2026, 8, 31)

  @Test
  fun `remand collapses the MTD, then tagged bail overwrites the unused days`() {
    // YJP: 70 days remand + 5 days tagged bail -> MTD collapsed-unused "with 4 unused days", SLED applied
    val outcome = YjpMetadataBuilder.adjustmentOutcome(start, unadjustedSled, unadjustedMtd, remandDays = 70, taggedBailDays = 5)
    assertThat(outcome).isEqualTo(YjpMetadataBuilder.AdjustmentOutcome(sled = APPLIED, mtd = COLLAPSED, unusedAdjustmentDays = 4))

    val mtd = YjpMetadataBuilder.finalDate(start, outcome.mtd, unadjustedMtd, 75, outcome.unusedAdjustmentDays)
    assertThat(mtd.metadata.status).isEqualTo("collapsed-unused")
    assertThat(mtd.metadata.message).isEqualTo("Date was collapsed to sentence date, with 4 unused days ")
    assertThat(mtd.metadata.dayOfWeek).isEqualTo("Friday")

    val sled = YjpMetadataBuilder.finalDate(LocalDate.of(2026, 6, 17), outcome.sled, unadjustedSled, 75, outcome.unusedAdjustmentDays)
    assertThat(sled.metadata.status).isEqualTo("applied")
    assertThat(sled.metadata.message).isEqualTo("31 August 2026 minus 75 days")
    assertThat(sled.metadata.dayOfWeek).isEqualTo("Wednesday")
  }

  @Test
  fun `tagged bail collapses an MTD that remand already moved`() {
    // YJP: 50 days remand + 20 days tagged bail -> MTD collapsed-unused "with 8 unused days", SLED applied
    val outcome = YjpMetadataBuilder.adjustmentOutcome(start, unadjustedSled, unadjustedMtd, remandDays = 50, taggedBailDays = 20)
    assertThat(outcome).isEqualTo(YjpMetadataBuilder.AdjustmentOutcome(sled = APPLIED, mtd = COLLAPSED, unusedAdjustmentDays = 8))
  }

  @Test
  fun `wording helpers match the YJP API`() {
    assertThat(YjpMetadataBuilder.pluralise(1, "day")).isEqualTo("1 day")
    assertThat(YjpMetadataBuilder.pluralise(2, "unused day")).isEqualTo("2 unused days")
    assertThat(YjpMetadataBuilder.ukDate(LocalDate.of(2026, 6, 9))).isEqualTo("9 June 2026")
  }
}
