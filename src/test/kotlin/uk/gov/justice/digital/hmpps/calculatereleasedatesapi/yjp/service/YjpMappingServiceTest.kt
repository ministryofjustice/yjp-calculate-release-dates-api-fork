package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNotNull
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.TestFixtures

class YjpMappingServiceTest {
    
    @Test
    fun `map function accepts calculation input`() {
        
        val input: CalculationResult = CalculationResult(
            dates = TestFixtures.calculationResult.dates,
            breakdownByReleaseDateType = TestFixtures.calculationResult.breakdownByReleaseDateType,
            otherDates = TestFixtures.calculationResult.otherDates,
            effectiveSentenceLength = TestFixtures.calculationResult.effectiveSentenceLength,
            ersedNotApplicableDueToDtoLaterThanCrd = TestFixtures.calculationResult.ersedNotApplicableDueToDtoLaterThanCrd,
            historicalTusedSource = TestFixtures.calculationResult.historicalTusedSource,
            sdsEarlyReleaseAllocatedTranche = TestFixtures.calculationResult.sdsEarlyReleaseAllocatedTranche,
            sdsEarlyReleaseTranche = TestFixtures.calculationResult.sdsEarlyReleaseTranche,
            affectedBySds40 = TestFixtures.calculationResult.affectedBySds40,
            affectedByProgressionModel = TestFixtures.calculationResult.affectedByProgressionModel,
            showSds40Hints = TestFixtures.calculationResult.showSds40Hints,
            usedPreviouslyRecordedSLED = TestFixtures.calculationResult.usedPreviouslyRecordedSLED,
            trancheAllocationByLegislationName = TestFixtures.calculationResult.trancheAllocationByLegislationName,
            sentencesImpactingFinalReleaseDate = TestFixtures.calculationResult.sentencesImpactingFinalReleaseDate
        )
        val result = YjpMappingService.map(
            calculationResult = TestFixtures.calculationResult,

        )
    }
    
    
}