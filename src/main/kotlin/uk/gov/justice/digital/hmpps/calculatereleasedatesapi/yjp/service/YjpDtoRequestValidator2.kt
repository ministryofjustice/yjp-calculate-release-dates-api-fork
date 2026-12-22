package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.SentenceType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.isPrePcscDtoWithDeductions
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpValidationError
import java.time.temporal.ChronoUnit

/**
 * YJP input rules. Written from scratch and deliberately NOT a CRDS
 * `validation.validator.Validator`: ValidationService collects every bean of that type, so implementing
 * it would run these rules in adult calculations.
 */
@Component
class YjpDtoRequestValidator2 {

  fun validate(request: YjpDtoCalculationRequest): List<YjpValidationError> = requiredFieldErrors(request) + sentenceErrors(request)

  private fun requiredFieldErrors(request: YjpDtoCalculationRequest): List<YjpValidationError> {
    val errors = mutableListOf<YjpValidationError>()
    if (request.dateOfBirth == null) {
      errors += YjpValidationError("dateOfBirth", DATE_OF_BIRTH_REQUIRED)
    }
    if (request.erdEligible == null) {
      errors += YjpValidationError("erdEligible", ERD_ELIGIBILITY_REQUIRED)
    }
    return errors
  }

  private fun sentenceErrors(request: YjpDtoCalculationRequest): List<YjpValidationError> {
    val terms = request.inputIndividualSentences
    if (terms.isEmpty()) {
      return listOf(YjpValidationError("inputIndividualSentences", AT_LEAST_ONE_SENTENCE))
    }
    return termErrors(terms) + deductionErrors(request, terms.first())
  }

  private fun termErrors(terms: List<YjpDtoSentence>): List<YjpValidationError> {
    val errors = mutableListOf<YjpValidationError>()
    terms.forEachIndexed { index, term ->
      if (term.durationMonths !in MIN_MONTHS..MAX_MONTHS) {
        errors += YjpValidationError("inputIndividualSentences[$index].durationMonths", SENTENCE_LENGTH_OUT_OF_RANGE)
      }
      val consecutiveTo = term.consecutiveToIndex
      if (consecutiveTo != null && consecutiveTo !in 0 until index) {
        errors += YjpValidationError("inputIndividualSentences[$index].consecutiveToIndex", CONSECUTIVE_TO_EARLIER_ONLY)
      }
    }
    return errors
  }

  // Deductions are linked to the first term, as in the YJP API
  private fun deductionErrors(request: YjpDtoCalculationRequest, firstTerm: YjpDtoSentence): List<YjpValidationError> {
    val errors = mutableListOf<YjpValidationError>()
    val remand = request.remandAdjustment
    if (remand != null && !remand.startDate.isBefore(firstTerm.from)) {
      errors += YjpValidationError("remandAdjustment.startDate", REMAND_START_NOT_BEFORE_SENTENCE)
    }
    val taggedBailDays = request.taggedBailAdjustment?.days ?: 0
    if (taggedBailDays < 0) {
      errors += YjpValidationError("taggedBailAdjustment.days", INVALID_TAGGED_BAIL_DAYS)
    }

    val remandDays = remand?.let { ChronoUnit.DAYS.between(it.startDate, firstTerm.from) } ?: 0
    val hasDeductions = remandDays > 0 || taggedBailDays > 0
    if (isPrePcscDtoWithDeductions(SentenceType.DetentionAndTrainingOrder, firstTerm.from, hasDeductions)) {
      errors += YjpValidationError("inputIndividualSentences[0].from", PRE_PCSC_DTO_WITH_DEDUCTIONS)
    }
    return errors
  }

  companion object {
    const val MIN_MONTHS = 4
    const val MAX_MONTHS = 24

    // Wording copied from yjb-platform packages/shared-types/schemas.ts (ValidationErrorMessages) where it exists
    const val SENTENCE_LENGTH_OUT_OF_RANGE = "Sentence length must be between $MIN_MONTHS and $MAX_MONTHS months"
    const val REMAND_START_NOT_BEFORE_SENTENCE = "Remand start date must be before the sentence date"
    const val ERD_ELIGIBILITY_REQUIRED = "Select if the child is eligible for early release"
    const val INVALID_TAGGED_BAIL_DAYS = "Please provide a valid number of tagged bail days"

    // New wording (no yjb-platform equivalent)
    const val DATE_OF_BIRTH_REQUIRED = "Enter the child's date of birth"
    const val AT_LEAST_ONE_SENTENCE = "Enter at least one sentence"
    const val CONSECUTIVE_TO_EARLIER_ONLY = "A sentence can only be consecutive to an earlier sentence"
    const val PRE_PCSC_DTO_WITH_DEDUCTIONS = "A DTO sentenced before 28 June 2022 can't have remand or tagged bail"
  }
}
