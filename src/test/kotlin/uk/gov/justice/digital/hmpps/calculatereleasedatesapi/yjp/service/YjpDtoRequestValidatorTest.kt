package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import java.time.LocalDate

class YjpDtoRequestValidatorTest {

  private val validator = YjpDtoRequestValidator()

  @Test
  fun `a valid request has no errors`() {
    assertThat(validator.validate(validRequest())).isEmpty()
  }

  private fun validRequest() = YjpDtoCalculationRequest(
    dateOfBirth = LocalDate.of(2011, 1, 1),
    erdEligible = true,
    inputIndividualSentences = listOf(YjpDtoSentence(from = SENTENCE_DATE, durationMonths = 6)),
  )

  private companion object {
    val SENTENCE_DATE: LocalDate = LocalDate.of(2026, 7, 1)
  }
}
