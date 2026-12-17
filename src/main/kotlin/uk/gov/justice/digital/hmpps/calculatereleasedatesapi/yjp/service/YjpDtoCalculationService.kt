package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError

/** validate -> map to a Booking -> run the existing CRDS engine -> translate. Nothing is saved. */
@Service
class YjpDtoCalculationService(
  private val validator: YjpDtoRequestValidator,
  private val mapper: YjpEngineInputMapper,
  private val calculationService: CalculationService,
  private val translator: YjpResultTranslator,
) {

  fun calculate(request: YjpDtoCalculationRequest): YjpDtoCalculationResponse {
    val errors = validator.validate(request)
    if (errors.isNotEmpty()) throw YjpValidationException(errors)

    val booking = mapper.toBooking(request)
    val output = calculationService.calculateReleaseDates(booking, CalculationUserInputs(), false)
    return translator.translate(
      output = output,
      erdEligible = request.erdEligible!!,
      remandDays = mapper.remandDays(request),
      taggedBailDays = request.taggedBailAdjustment?.days ?: 0,
    )
  }
}

class YjpValidationException(val errors: List<YjpValidationError>) : RuntimeException("YJP DTO request is invalid")
