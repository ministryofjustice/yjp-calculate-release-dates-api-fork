package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp

import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import java.time.Period

object TestFixtures {

  val emptyCalculationResult = CalculationResult(
    dates = emptyMap(),
    breakdownByReleaseDateType = emptyMap(),
    otherDates = emptyMap(),
    effectiveSentenceLength = Period.of(0, 0, 0),
    ersedNotApplicableDueToDtoLaterThanCrd = false,
  )

  val emptyCalculationOutput = CalculationOutput(
    sentences = emptyList(),
    sentenceGroup = emptyList(),
    calculationResult = emptyCalculationResult,
    sentenceLevelDates = emptyList(),
  )
}
