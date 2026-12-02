package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthValidationError

/** validate -> map to a Booking -> run the existing CRDS engine -> translate. Nothing is saved. */
@Service
class YouthDtoCalculationService(
  private val validator: YouthDtoRequestValidator,
  private val mapper: YouthEngineInputMapper,
  private val calculationService: CalculationService,
  private val translator: YouthResultTranslator,
) {

  fun calculate(request: YouthDtoCalculationRequest): YouthDtoCalculationResponse {
    val errors = validator.validate(request)
    if (errors.isNotEmpty()) throw YouthValidationException(errors)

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

class YouthValidationException(val errors: List<YouthValidationError>) : RuntimeException("Youth DTO request is invalid")
