
package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment

import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.assertNotNull
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationServiceTest
import java.time.LocalDate
import kotlin.test.assertContains

class YjpBookingServiceTest {


    // getBooking doesn't call the engine, so a mock CalculationService is enough (no Spring needed)
    private val service = YjpBookingService(mock<CalculationService>())
    @Test 
    fun `Returns a booking object for single DTO sentence of 11 months`() {
        //this is mock data
         val input = YjpInput(
            offenderName = "Test Child",
            dateOfBirth = LocalDate.of(2011, 1, 1),
            erdEligible = true,
            inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
            remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
            taggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
        )
        val bookingResult = service.getBooking(input)
        
        assertEquals(bookingResult.offender.dateOfBirth, input.dateOfBirth)
        assertFalse(bookingResult.offender.isActiveSexOffender)
        assertNotNull(bookingResult.offender.reference)

        assertTrue(bookingResult.sentences.size == 1)
        assertNotNull(bookingResult.sentences[0].offence)
        
        
    
    }
}