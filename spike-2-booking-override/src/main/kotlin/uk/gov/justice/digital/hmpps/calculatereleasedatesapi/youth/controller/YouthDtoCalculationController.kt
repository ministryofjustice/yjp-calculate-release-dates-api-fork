package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthValidationError
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthValidationErrorResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service.YouthDtoCalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service.YouthValidationException

// The role name is a placeholder, to be agreed with HMPPS Auth.
@RestController
@RequestMapping("/youth/dto", produces = [MediaType.APPLICATION_JSON_VALUE])
@Tag(name = "youth-dto-controller", description = "DTO calculations for under-18s from user-entered data (no NOMIS)")
class YouthDtoCalculationController(
  private val youthDtoCalculationService: YouthDtoCalculationService,
) {

  @PostMapping("/calculations")
  @PreAuthorize("hasRole('CALCULATE_RELEASE_DATES__YOUTH_DTO__RW')")
  @Operation(summary = "Calculate DTO dates from user-entered data, in the YJP API's response shape")
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Dates calculated"),
      ApiResponse(responseCode = "400", description = "The request is invalid. Body: {errors: [...]}"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun calculate(@RequestBody request: YouthDtoCalculationRequest): YouthDtoCalculationResponse = youthDtoCalculationService.calculate(request)

  // Controller-local handlers only. A global @RestControllerAdvice would change CRDS's error handling.
  @ExceptionHandler(YouthValidationException::class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  fun handleValidation(e: YouthValidationException): YouthValidationErrorResponse = YouthValidationErrorResponse(e.errors)

  @ExceptionHandler(HttpMessageNotReadableException::class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  fun handleUnreadable(e: HttpMessageNotReadableException): YouthValidationErrorResponse = YouthValidationErrorResponse(listOf(YouthValidationError(path = "", message = "The request body could not be read")))
}
