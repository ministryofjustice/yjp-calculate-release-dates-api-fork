package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.RemandOverlappingSentenceValidator
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.ValidateSentenceHasNotBeenExtinguished
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError

/**
 * Runs chosen CRDS checks on the calculated result, so YJP picks up any change to those rules.
 * Calls the CRDS validators directly: ValidationService needs NOMIS source data, which YJP doesn't have.
 */
@Component
class YjpCalculationValidator(
  private val sentenceNotExtinguished: ValidateSentenceHasNotBeenExtinguished,
  private val remandNotOverlappingSentence: RemandOverlappingSentenceValidator,
) {

  fun validate(output: CalculationOutput, booking: Booking): List<YjpValidationError> {
    val errors = mutableListOf<YjpValidationError>()

    // The CRDS message links to the Adjustments service, so use YJP wording. Its first argument names the
    // deductions, e.g. "remand and tagged bail". The error is about the request as a whole, so it has no path.
    sentenceNotExtinguished.validate(output, booking).forEach {
      val deductions = it.arguments.first()
      errors += YjpValidationError("", "The amount of $deductions exceeds the custodial period")
    }

    remandNotOverlappingSentence.validate(output, booking).forEach {
      errors += YjpValidationError("remandAdjustment", it.message)
    }

    return errors
  }
}
