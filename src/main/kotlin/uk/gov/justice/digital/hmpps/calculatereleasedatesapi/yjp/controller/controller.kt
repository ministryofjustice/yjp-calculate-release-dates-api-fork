package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.security.access.prepost.PreAuthorize
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpBookingService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput

@RestController
@RequestMapping("yjp/dto", produces = [MediaType.APPLICATION_JSON_VALUE])
class YJPDtoCalculationController(
    private val yjpDtoCalculationService: YjpBookingService
) {
    @PostMapping("/calculations")
    @PreAuthorize("hasRole('CALCULATE_RELEASE_DATES__YOUTH_DTO__RW')")
    // Returns the Booking built from the input, so you can see what the engine receives
    fun calculate(@RequestBody req: YjpInput): Booking = yjpDtoCalculationService.calculate(req)
}

