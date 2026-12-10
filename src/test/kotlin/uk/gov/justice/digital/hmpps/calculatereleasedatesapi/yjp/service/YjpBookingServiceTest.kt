package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNotNull
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.SpringTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment
import java.time.LocalDate

/*
 * Uses the REAL calculation engine. SpringTestBase (as used by CalculationExampleTests) builds the whole
 * CalculationService graph with no database; only BankHolidayService is mocked, with the default bank holidays.
 */
class YjpBookingServiceTest2 : SpringTestBase() {

  @Autowired
  private lateinit var calculationService: CalculationService

  // Built on first use, after Spring has injected calculationService
  private val bookingService by lazy { YjpBookingService(calculationService) }

  // UI values from the YJP example: docs/claude-output-local/architecture-proposal/yjp-api-endpoints.md lines 47-59
  private fun getInput(): YjpInput = YjpInput(
    offenderName = "Test Child",
    dateOfBirth = LocalDate.of(2011, 1, 1), // the YJP example gives no date of birth
    erdEligible = true,
    inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
    remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
    taggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
  )

  @Test
  fun `Returns a booking object for single DTO sentence of 11 months`() {
    val input = getInput()

    val bookingResult = bookingService.getBooking(input)

    assertEquals(input.dateOfBirth, bookingResult.offender.dateOfBirth)
    assertFalse(bookingResult.offender.isActiveSexOffender)
    assertNotNull(bookingResult.offender.reference)
    assertTrue(bookingResult.sentences.size == 1)
    assertNotNull(bookingResult.sentences[0].offence)
  }

  @Test
  fun `Calculates the YJP example dates with the real engine`() {
    // YJP has no NOMIS sentence/offence user answers, so the defaults are the real values
    val result = bookingService.calculate(getInput())
    val dates = result.calculationResult.dates

    // Expected values: what the YJP frontend shows for this example
    assertEquals(LocalDate.of(2026, 11, 24), dates[ReleaseDateType.MTD]) // Final MTD
    assertEquals(LocalDate.of(2027, 5, 10), dates[ReleaseDateType.SED]) // SLED
    assertEquals(LocalDate.of(2026, 10, 24), dates[ReleaseDateType.ETD])
    assertEquals(LocalDate.of(2026, 12, 24), dates[ReleaseDateType.LTD])

    val sentenceCalculation = result.sentences[0].sentenceCalculation
    assertEquals(334, sentenceCalculation.numberOfDaysToSentenceExpiryDate) // term length
    assertEquals(167, sentenceCalculation.numberOfDaysToDeterminateReleaseDate) // custodial period
    assertEquals(18, sentenceCalculation.adjustments.deductions) // 15 remand + 3 tagged bail
  }
}
