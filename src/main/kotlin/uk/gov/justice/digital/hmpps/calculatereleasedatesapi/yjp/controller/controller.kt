package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpBookingService

@RestController
@RequestMapping("yjp/dto", produces = [MediaType.APPLICATION_JSON_VALUE])
class YJPDtoCalculationController(
  private val yjpDtoCalculationService: YjpBookingService,
) {
  // Builds booking object, passes it to calculation engine, returns output
  @PostMapping("/calculations")
  @PreAuthorize("hasRole('CALCULATE_RELEASE_DATES__YOUTH_DTO__RW')")
  fun calculate(@RequestBody req: YjpInput): CalculationOutput = yjpDtoCalculationService.calculate(req)
}
