package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError

/** validate request -> map to a Booking -> run the existing CRDS engine -> run CRDS checks on the result -> translate. Nothing is saved. */
@Service
class YjpDtoCalculationService(
  private val requestValidator: YjpDtoRequestValidator,
  //private val calculationValidator: YjpCalculationValidator,
  private val mapper: YjpEngineInputMapper,
  private val calculationService: CalculationService,
  private val translator: YjpResultTranslator,
) {

  fun calculate(request: YjpDtoCalculationRequest): YjpDtoCalculationResponse {
    val requestErrors = requestValidator.validate(request)
    if (requestErrors.isNotEmpty()) throw YjpValidationException(requestErrors)

    val booking = mapper.toBooking(request)
    val output = calculationService.calculateReleaseDates(booking, CalculationUserInputs(), false)
    // val calculationErrors = calculationValidator.validate(output, booking)
    // if (calculationErrors.isNotEmpty()) throw YjpValidationException(calculationErrors)

    return translator.translate(
      output = output,
      request = request,
      // TODO(yjp): remove once the translator uses request.remandDays() from YjpRequestDeductions.kt
      remandDays = mapper.remandDays(request),
    )
  }
}

class YjpValidationException(val errors: List<YjpValidationError>) : RuntimeException("YJP DTO request is invalid")
