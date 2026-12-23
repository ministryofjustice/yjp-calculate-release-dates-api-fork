package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpTaggedBailAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError
import java.time.LocalDate

class YjpDtoRequestValidatorTest {

  private val validator = YjpDtoRequestValidator()

  @Test
  fun `a valid request has no errors`() {
    assertThat(validator.validate(validRequest())).isEmpty()
  }

  @Test
  fun `a missing date of birth and ERD eligibility each give a field error`() {
    val request = validRequest().copy(dateOfBirth = null, erdEligible = null)

    assertThat(validator.validate(request)).containsExactlyInAnyOrder(
      YjpValidationError("dateOfBirth", YjpDtoRequestValidator.DATE_OF_BIRTH_REQUIRED),
      YjpValidationError("erdEligible", YjpDtoRequestValidator.ERD_ELIGIBILITY_REQUIRED),
    )
  }

  @Test
  fun `no sentences gives only the at least one sentence error, skipping the deduction checks`() {
    // Remand on the sentence date and negative tagged bail would each be an error if there were sentences
    val request = validRequest().copy(
      inputIndividualSentences = emptyList(),
      remandAdjustment = YjpRemandAdjustment(startDate = SENTENCE_DATE),
      taggedBailAdjustment = YjpTaggedBailAdjustment(days = -1),
    )

    assertThat(validator.validate(request)).containsExactly(
      YjpValidationError("inputIndividualSentences", YjpDtoRequestValidator.AT_LEAST_ONE_SENTENCE),
    )
  }

  @Test
  fun `with a sentence, remand on the sentence date and negative tagged bail each give an error`() {
    val request = validRequest().copy(
      remandAdjustment = YjpRemandAdjustment(startDate = SENTENCE_DATE),
      taggedBailAdjustment = YjpTaggedBailAdjustment(days = -1),
    )

    assertThat(validator.validate(request)).containsExactlyInAnyOrder(
      YjpValidationError("remandAdjustment.startDate", YjpDtoRequestValidator.REMAND_START_NOT_BEFORE_SENTENCE),
      YjpValidationError("taggedBailAdjustment.days", YjpDtoRequestValidator.INVALID_TAGGED_BAIL_DAYS),
    )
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
