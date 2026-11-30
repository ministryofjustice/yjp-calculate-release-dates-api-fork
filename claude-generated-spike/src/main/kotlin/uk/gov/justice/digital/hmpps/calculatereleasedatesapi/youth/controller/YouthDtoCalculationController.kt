package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service.YouthDtoCalculationService

// SPIKE: role name is a placeholder, to be agreed with HMPPS.
@RestController
@RequestMapping("/youth/dto", produces = [MediaType.APPLICATION_JSON_VALUE])
@Tag(name = "youth-dto-controller", description = "SPIKE: DTO calculations for under-18s from user-entered data (no NOMIS)")
class YouthDtoCalculationController(
  private val youthDtoCalculationService: YouthDtoCalculationService,
) {

  @PostMapping("/calculations")
  @PreAuthorize("hasRole('CALCULATE_RELEASE_DATES__YOUTH_DTO__RW')")
  @ResponseBody
  @Operation(summary = "Calculate DTO dates from user-entered data")
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Calculated, or validation messages returned"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun calculate(@RequestBody request: YouthDtoCalculationRequest): YouthDtoCalculationResponse = youthDtoCalculationService.calculate(request)
}
