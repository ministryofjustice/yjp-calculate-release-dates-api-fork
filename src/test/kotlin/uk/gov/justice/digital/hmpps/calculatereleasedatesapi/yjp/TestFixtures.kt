package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import java.time.Period

object TestFixtures {

  val calculationResult = CalculationResult(
    dates = emptyMap(),
    breakdownByReleaseDateType = emptyMap(),
    otherDates = emptyMap(),
    effectiveSentenceLength = Period.of(0, 0, 0),
    ersedNotApplicableDueToDtoLaterThanCrd = false,
  )

  val calculationOutput = CalculationOutput(
    sentences = emptyList(),
    sentenceGroup = emptyList(),
    calculationResult = calculationResult,
    sentenceLevelDates = emptyList(),
  )
}
