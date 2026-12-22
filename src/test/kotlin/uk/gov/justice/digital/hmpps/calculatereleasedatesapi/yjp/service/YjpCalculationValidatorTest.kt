package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationCode
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationMessage
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.RemandOverlappingSentenceValidator
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.ValidateSentenceHasNotBeenExtinguished
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError

class YjpCalculationValidatorTest {

  private val sentenceNotExtinguished = mock<ValidateSentenceHasNotBeenExtinguished>()
  private val remandNotOverlappingSentence = mock<RemandOverlappingSentenceValidator>()
  private val validator = YjpCalculationValidator(sentenceNotExtinguished, remandNotOverlappingSentence)

  private val output = mock<CalculationOutput>()
  private val booking = mock<Booking>()

  @Test
  fun `returns no errors when the CRDS checks pass`() {
    whenever(sentenceNotExtinguished.validate(output, booking)).thenReturn(emptyList())
    whenever(remandNotOverlappingSentence.validate(output, booking)).thenReturn(emptyList())

    assertThat(validator.validate(output, booking)).isEmpty()
  }

  @Test
  fun `deductions that put release before the sentence date give a YJP error`() {
    whenever(sentenceNotExtinguished.validate(output, booking)).thenReturn(
      listOf(ValidationMessage(ValidationCode.RELEASE_DATE_BEFORE_SENTENCE_DATE, listOf("tagged bail", "https://adjustments", "ref"))),
    )
    whenever(remandNotOverlappingSentence.validate(output, booking)).thenReturn(emptyList())

    assertThat(validator.validate(output, booking)).containsExactly(
      YjpValidationError("", "The amount of tagged bail exceeds the custodial period"),
    )
  }

  @Test
  fun `remand that overlaps a sentence gives a YJP error on the remand`() {
    whenever(sentenceNotExtinguished.validate(output, booking)).thenReturn(emptyList())
    whenever(remandNotOverlappingSentence.validate(output, booking)).thenReturn(
      listOf(ValidationMessage(ValidationCode.REMAND_OVERLAPS_WITH_SENTENCE, listOf("2026-01-01", "2026-06-30", "2026-03-01", "2026-04-01"))),
    )

    assertThat(validator.validate(output, booking)).containsExactly(
      YjpValidationError("remandAdjustment", "Remand time cannot be credited when a custodial sentence is being served."),
    )
  }
}
