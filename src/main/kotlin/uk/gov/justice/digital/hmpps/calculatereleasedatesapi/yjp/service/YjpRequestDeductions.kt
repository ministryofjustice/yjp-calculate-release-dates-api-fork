package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.YjpDtoSentence
import java.time.temporal.ChronoUnit

/*
 * Values worked out from the request, in one place so the validator, mapper and translator agree.
 * Deductions are linked to the first term, as in the YJP API.
 * Extension functions, not members of the request: the request is the API contract, and Jackson and springdoc
 * would treat member properties as part of it.
 */

/** The first sentence. Only call once the request is known to have at least one sentence. */
fun YjpDtoCalculationRequest.firstTerm(): YjpDtoSentence = this.inputIndividualSentences.first()

/**
 * Days on remand before the first sentence, as in the YJP API's calculateRemandDays.
 * 0 when there is no remand, or when the remand starts on or after the sentence date.
 */
fun YjpDtoCalculationRequest.remandDays(): Int {
  val remand = this.remandAdjustment ?: return 0
  val daysOnRemand = ChronoUnit.DAYS.between(remand.startDate, this.firstTerm().from).toInt()
  return maxOf(daysOnRemand, 0)
}

/** True when there's remand that counts: it starts before the first sentence. */
fun YjpDtoCalculationRequest.hasRemandDays(): Boolean = this.remandDays() > 0

fun YjpDtoCalculationRequest.taggedBailDays(): Int = this.taggedBailAdjustment?.days ?: 0

fun YjpDtoCalculationRequest.hasDeductions(): Boolean = this.hasRemandDays() || this.taggedBailDays() > 0
