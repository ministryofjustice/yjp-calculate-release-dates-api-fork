package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNotNull
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.ReleaseDateCalculationBreakdown
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.remandandsentencing.model.Period
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.TestFixtures
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import java.time.LocalDate

class YjpMappingServiceTest {
  private val yjpMappingService = YjpMappingService()
  
  /*
    YJPController returns a CalculationOutput object, which is passed to the mapping service.
    The mapping service returns a YJPOutput object.
   */

  @Test
  fun `map function accepts CalculationOutput as an input`() {
    val input = TestFixtures.calculationOutput
    val result = yjpMappingService.map(input)

    assertThat(result).isNotNull
  }
  
  @Test
  fun `map function returns YJPOutput object`() {
    val input = TestFixtures.emptyCalculationOutput
    val result = yjpMappingService.map(input)
    
    val expectedOutput = YjpOutput(
        calculatedTerms = listOf(),
        effectiveDates = EffectiveDates(),
        effectiveDatesPastAdjustments = listOf(),
        ltd = null,
        etd = null,
        erd = null,
        unusedAdjustmentDays = null,
        remandPeriodDays = null,
    )

    assertThat(result).isEqualTo(expectedOutput)
  }
  
  @Test
  fun `map function creates YJPOutput object with ltd value`() {
    val testLocalDate = LocalDate.of(2024, 1, 1)
    val ltdMap: Map<ReleaseDateType, LocalDate> = mapOf(ReleaseDateType.LTD to testLocalDate)
    val input = TestFixtures.emptyCalculationOutput.copy(
      calculationResult = TestFixtures.emptyCalculationResult.copy(dates = ltdMap),
    )
    val yjpOutputResult: YjpOutput = yjpMappingService.map(input)

    assertThat(yjpOutputResult.ltd).isEqualTo(testLocalDate)

  }
  
  @Test
  fun `map function creates YJPOutput object with etd value`() {
    val testEtdLocalDate = LocalDate.of(2022, 1, 2)
    val etdMap: Map<ReleaseDateType, LocalDate> = mapOf(ReleaseDateType.ETD to testEtdLocalDate)
    val input = TestFixtures.emptyCalculationOutput.copy(
      calculationResult = TestFixtures.emptyCalculationResult.copy(dates = etdMap),
    )
    val yjpOutputResult: YjpOutput = yjpMappingService.map(input)
    
    assertThat(yjpOutputResult.etd).isEqualTo(testEtdLocalDate)
  }
  
  @Test
  fun `map function creates YJPOutput object with etd and ltd values`() {
    val testEtdLocalDate = LocalDate.of(2022, 1, 2)
    val testLtdLocalDate = LocalDate.of(2023, 1, 3)
    val etdMap: Map<ReleaseDateType, LocalDate> = mapOf(ReleaseDateType.ETD to testEtdLocalDate)
    val ltdMap: Map<ReleaseDateType, LocalDate> = mapOf(ReleaseDateType.LTD to testLtdLocalDate)
    val input = TestFixtures.calculationOutput.copy(
      calculationResult = TestFixtures.calculationOutput.calculationResult.copy(
          dates = mapOf(
            ReleaseDateType.ETD to testEtdLocalDate,
            ReleaseDateType.LTD to testLtdLocalDate
          )
    )
    )
    val yjpOutputResult: YjpOutput = yjpMappingService.map(input)
    
    assertThat(yjpOutputResult.etd).isEqualTo(testEtdLocalDate)
    assertThat(yjpOutputResult.ltd).isEqualTo(testLtdLocalDate)
  }
  
//   @Test
//   fun `map function creates YJPOutput object with erd value`() {
//     val testErdLocalDate = LocalDate.of(2023, 1, 3)
//     val erdMap: Map<ReleaseDateType, LocalDate> = mapOf(ReleaseDateType.ERD to testErdLocalDate)
//     val input = TestFixtures.calculationOutput.copy(
//       calculationResult = TestFixtures.calculationOutput.calculationResult.copy(dates = erdMap),
//     )
//     val yjpOutputResult: YjpOutput = yjpMappingService.map(input)

//     assertThat(yjpOutputResult.erd).isEqualTo(testErdLocalDate)
//   }
  
  @Test
  fun `map function converts CalculationOutput SED to YJPOutput object with sled value`() {
    val testSedLocalDate = LocalDate.of(2024, 5, 10)
    val input = TestFixtures.calculationOutput.copy(
      calculationResult = TestFixtures.calculationOutput.calculationResult.copy(
        dates = mapOf(
          ReleaseDateType.SED to testSedLocalDate,
        ),
      ),
    )
    val yjpOutputResult = yjpMappingService.map(input)

    assertThat(yjpOutputResult.effectiveDates?.sled).isEqualTo(testSedLocalDate)
  }
  
  @Test
  fun `map function creates YJPOutput object with mtd value`() {
    val testMtdLocalDate = LocalDate.of(2023, 8, 15)
    val input = TestFixtures.calculationOutput.copy(
      calculationResult = TestFixtures.calculationOutput.calculationResult.copy(
        dates = mapOf(
          ReleaseDateType.MTD to testMtdLocalDate,
        ),
      ),
    )
    val yjpOutputResult = yjpMappingService.map(input)

    assertThat(yjpOutputResult.effectiveDates?.mtd).isEqualTo(testMtdLocalDate)
  }
  
  @Test
  fun `map function creates YJPOutput object with sed as sled and mtd values`() {
    val testSedLocalDate = LocalDate.of(2024, 5, 10)
    val testMtdLocalDate = LocalDate.of(2023, 8, 15)
    val input = TestFixtures.calculationOutput.copy(
      calculationResult = TestFixtures.calculationOutput.calculationResult.copy(
        dates = mapOf(
          ReleaseDateType.SED to testSedLocalDate,
          ReleaseDateType.MTD to testMtdLocalDate,
        ),
      ),
    )

    val yjpOutputResult = yjpMappingService.map(input)

    assertThat(yjpOutputResult.effectiveDates?.sled).isEqualTo(testSedLocalDate)
    assertThat(yjpOutputResult.effectiveDates?.mtd).isEqualTo(testMtdLocalDate)
  }
  
  @Test
  fun `map function creates YJPOutput object with tused`() {
    val testTusedLocalDate = LocalDate.of(2025, 5, 5)
    val input = TestFixtures.calculationOutput.copy(
      calculationResult = TestFixtures.calculationOutput.calculationResult.copy(
        dates = mapOf(
          ReleaseDateType.TUSED to testTusedLocalDate,
        ),
      ),
    )

    val yjpOutputResult = yjpMappingService.map(input)

    assertThat(yjpOutputResult.effectiveDates?.tused).isEqualTo(testTusedLocalDate)
  }

}
