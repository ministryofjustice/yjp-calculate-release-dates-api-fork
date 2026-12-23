package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.adjustmentsapi.model.AdjustmentDto
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.CalculationSourceData
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.SentenceCalculationType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.isPrePcscDtoWithDeductions
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationCode
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationMessage
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationOrder

@Component
class PrePcscDtoAdjustmentValidator : PreCalculationSourceDataValidator {

  override fun validate(sourceData: CalculationSourceData): List<ValidationMessage> {
    val messages = mutableListOf<ValidationMessage>()
    val adjustments = mutableSetOf<String>()
    val remandAndTaggedBail = getRemandAndTaggedBail(sourceData)

    // Every adjustment in this list is remand or tagged bail
    remandAndTaggedBail.forEach { adjustment ->
      val sentence = sourceData.sentenceAndOffences.firstOrNull { it.sentenceSequence == adjustment.sentenceSequence }
      if (sentence != null &&
        isPrePcscDtoWithDeductions(
          sentenceType = SentenceCalculationType.from(sentence.sentenceCalculationType).sentenceType,
          sentenceDate = sentence.sentenceDate,
          hasRemandOrTaggedBail = true,
        )
      ) {
        adjustments.add(adjustment.type)
      }
    }

    if (adjustments.size > 0) {
      val adjustmentString = adjustments.joinToString(separator = " and ") { it.lowercase() }
      messages.add(
        ValidationMessage(
          ValidationCode.PRE_PCSC_DTO_WITH_ADJUSTMENT,
          listOf(adjustmentString.replace("_", " ")),
        ),
      )
    }
    return messages
  }

  private fun getRemandAndTaggedBail(sourceData: CalculationSourceData): List<RemandAndTaggedBail> = sourceData.bookingAndSentenceAdjustments.adjustmentsApiData.filter { it.adjustmentType == AdjustmentDto.AdjustmentType.REMAND || it.adjustmentType == AdjustmentDto.AdjustmentType.TAGGED_BAIL }.map { RemandAndTaggedBail(it.sentenceSequence!!, it.adjustmentType.toString()) }

  override fun validationOrder() = ValidationOrder.INVALID
}
data class RemandAndTaggedBail(
  val sentenceSequence: Int,
  val type: String,
)
