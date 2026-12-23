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
      YjpValidationError("dateOfBirth", "Enter the child's date of birth"),
      YjpValidationError("erdEligible", "Select if the child is eligible for early release"),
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
      YjpValidationError("inputIndividualSentences", "Enter at least one sentence"),
    )
  }

  @Test
  fun `with a sentence, remand on the sentence date and negative tagged bail each give an error`() {
    val request = validRequest().copy(
      remandAdjustment = YjpRemandAdjustment(startDate = SENTENCE_DATE),
      taggedBailAdjustment = YjpTaggedBailAdjustment(days = -1),
    )

    assertThat(validator.validate(request)).containsExactlyInAnyOrder(
      YjpValidationError("remandAdjustment.startDate", "Remand start date must be before the sentence date"),
      YjpValidationError("taggedBailAdjustment.days", "Please provide a valid number of tagged bail days"),
    )
  }

  @Test
  fun `sentences from 4 to 24 months are accepted, shorter or longer are not`() {
    val request = validRequest().copy(
      inputIndividualSentences = listOf(3, 4, 24, 25).map { YjpDtoSentence(from = SENTENCE_DATE, durationMonths = it) },
    )

    assertThat(validator.validate(request)).containsExactlyInAnyOrder(
      YjpValidationError("inputIndividualSentences[0].durationMonths", "Sentence length must be between 4 and 24 months"),
      YjpValidationError("inputIndividualSentences[3].durationMonths", "Sentence length must be between 4 and 24 months"),
    )
  }

  @Test
  fun `remand starting the day before the sentence and 0 days of tagged bail are accepted`() {
    val request = validRequest().copy(
      remandAdjustment = YjpRemandAdjustment(startDate = SENTENCE_DATE.minusDays(1)),
      taggedBailAdjustment = YjpTaggedBailAdjustment(days = 0),
    )

    assertThat(validator.validate(request)).isEmpty()
  }

  @Test
  fun `a DTO sentenced before 28 June 2022 can't have tagged bail, one sentenced on that date can`() {
    fun withTaggedBailSentencedOn(date: LocalDate) = validRequest().copy(
      inputIndividualSentences = listOf(YjpDtoSentence(from = date, durationMonths = 6)),
      taggedBailAdjustment = YjpTaggedBailAdjustment(days = 5),
    )

    assertThat(validator.validate(withTaggedBailSentencedOn(LocalDate.of(2022, 6, 27)))).containsExactly(
      YjpValidationError("inputIndividualSentences[0].from", "A DTO sentenced before 28 June 2022 can't have remand or tagged bail"),
    )
    assertThat(validator.validate(withTaggedBailSentencedOn(LocalDate.of(2022, 6, 28)))).isEmpty()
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
