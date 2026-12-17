package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationOutput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationResult
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.CalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.EffectiveDates
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import java.time.LocalDate

@Service
class YjpMappingService  {

  fun map(calculationOutput: CalculationOutput): YjpOutput {
        val calculationResulltDates: Map<ReleaseDateType, LocalDate> = calculationOutput.calculationResult.dates
    
        return  YjpOutput(
            calculatedTerms = listOf(CalculatedTerm(
                inputSentence = null,
                totalDaysInTerm = null,
                totalDaysMTD = null,
                sled = calculationResulltDates[ReleaseDateType.SED],
                mtd = calculationResulltDates[ReleaseDateType.MTD],
            )),  
            effectiveDates = EffectiveDates(
                sled = calculationResulltDates[ReleaseDateType.SED],
                mtd = calculationResulltDates[ReleaseDateType.MTD],
                tused = calculationResulltDates[ReleaseDateType.TUSED],
            ),  
            ltd = calculationResulltDates[ReleaseDateType.LTD],
            etd = calculationResulltDates[ReleaseDateType.ETD],
            //ersd = calculationResulltDates[ReleaseDateType.ERSD], --- IS THIS CORRECT? ---
            erd = calculationResulltDates[ReleaseDateType.ESED], //or ERSED? --- IS THIS CORRECT? ---
        )
    }
}
