package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service

import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.adjustmentsapi.model.AdjustmentDto
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.ReleaseDateType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.AdjustmentsSourceData
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.NormalisedSentenceAndOffence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SDSEarlyReleaseExclusionType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceAndOffenceWithReleaseArrangements
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.CalculationSourceData
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.OffenderOffence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.PrisonerDetails
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.SentenceCalculationType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.SentenceTerms
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.BookingService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.ValidationOrder
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.service.ValidationService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationRequest
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoCalculationResponse
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.model.YouthDtoDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * SPIKE: maps a YJP-like request onto the same CalculationSourceData the NOMIS path builds,
 * then follows the RelevantRemandService / UnusedDeductionsCalculationService pattern:
 * validate -> BookingService.getBooking -> CalculationService.calculateReleaseDates.
 * Nothing is persisted and no prisoner lookup is made.
 */
@Service
class YouthDtoCalculationService(
  private val validationService: ValidationService,
  private val bookingService: BookingService,
  private val calculationService: CalculationService,
) {

  fun calculate(request: YouthDtoCalculationRequest): YouthDtoCalculationResponse {
    val firstSentenceDate = request.inputIndividualSentences.minOf { it.from }
    val remandDays = request.remandAdjustment
      ?.let { ChronoUnit.DAYS.between(it.startDate, firstSentenceDate).toInt() }
      ?: 0
    val sourceData = toSourceData(request, firstSentenceDate, remandDays)
    val userInputs = CalculationUserInputs()

    val validationMessages = validationService.validate(sourceData, userInputs, ValidationOrder.INVALID)
    if (validationMessages.isNotEmpty()) {
      return YouthDtoCalculationResponse(
        sled = null,
        mtd = null,
        etd = YouthDtoDate(null, NOT_CALCULATED),
        ltd = YouthDtoDate(null, NOT_CALCULATED),
        erd = YouthDtoDate(null, NOT_CALCULATED),
        remandDays = remandDays,
        engineDates = emptyMap(),
        validationMessages = validationMessages,
      )
    }

    val booking = bookingService.getBooking(sourceData)
    val output = calculationService.calculateReleaseDates(booking, userInputs, calculateSentenceLevelDates = false)
    val dates = output.calculationResult.dates
    val mtd = dates[ReleaseDateType.MTD]
    val etd = YouthDtoDate(dates[ReleaseDateType.ETD], transferStatus(mtd, dates[ReleaseDateType.ETD]))
    val ltd = YouthDtoDate(dates[ReleaseDateType.LTD], transferStatus(mtd, dates[ReleaseDateType.LTD]))
    // ERD has no engine equivalent. Copies the YJP API rule: ERD = ETD when eligible.
    val erd = if (request.erdEligible) etd else YouthDtoDate(null, NOT_ELIGIBLE)

    return YouthDtoCalculationResponse(
      sled = dates[ReleaseDateType.SLED] ?: dates[ReleaseDateType.SED],
      mtd = mtd,
      etd = etd,
      ltd = ltd,
      erd = erd,
      remandDays = remandDays,
      engineDates = dates,
    )
  }

  private fun transferStatus(mtd: LocalDate?, transferDate: LocalDate?): String {
    if (mtd == null || transferDate == null) return NOT_CALCULATED
    val months = kotlin.math.abs(ChronoUnit.MONTHS.between(mtd.withDayOfMonth(1), transferDate.withDayOfMonth(1)))
    return when (months) {
      1L -> "1_month"
      2L -> "2_months"
      else -> "unknown"
    }
  }

  private fun toSourceData(request: YouthDtoCalculationRequest, firstSentenceDate: LocalDate, remandDays: Int): CalculationSourceData {
    val sentences = request.inputIndividualSentences.mapIndexed { index, sentence ->
      val sequence = index + 1
      NormalisedSentenceAndOffence(
        bookingId = BOOKING_ID,
        sentenceSequence = sequence,
        lineSequence = sequence,
        caseSequence = 1,
        consecutiveToSequence = sentence.consecutiveToIndex?.let { it + 1 },
        sentenceStatus = "A",
        sentenceCategory = "2020",
        sentenceCalculationType = SentenceCalculationType.DTO.name,
        sentenceTypeDescription = "Detention and training order",
        sentenceDate = sentence.from,
        terms = listOf(SentenceTerms(months = sentence.durationMonths)),
        // Placeholder offence: YJP does not capture offences today.
        offence = OffenderOffence(
          offenderChargeId = sequence.toLong(),
          offenceStartDate = sentence.from.minusDays(1),
          offenceCode = PLACEHOLDER_OFFENCE_CODE,
          offenceDescription = "Placeholder offence (YJP)",
        ),
        caseReference = null,
        courtId = null,
        courtDescription = null,
        courtTypeCode = null,
        fineAmount = null,
        revocationDates = emptyList(),
      )
    }.map {
      SentenceAndOffenceWithReleaseArrangements(
        source = it,
        isSdsPlus = false,
        isSDSPlusEligibleSentenceTypeLengthAndOffence = false,
        hasAnSDSExclusion = SDSEarlyReleaseExclusionType.NO,
      )
    }

    val adjustments = buildList {
      if (request.remandAdjustment != null && remandDays > 0) {
        add(
          AdjustmentDto(
            bookingId = BOOKING_ID,
            person = PERSON,
            adjustmentType = AdjustmentDto.AdjustmentType.REMAND,
            fromDate = request.remandAdjustment.startDate,
            toDate = firstSentenceDate.minusDays(1),
            effectiveDays = remandDays,
            sentenceSequence = 1,
          ),
        )
      }
      if (request.taggedBailAdjustment != null && request.taggedBailAdjustment.days > 0) {
        add(
          AdjustmentDto(
            bookingId = BOOKING_ID,
            person = PERSON,
            adjustmentType = AdjustmentDto.AdjustmentType.TAGGED_BAIL,
            effectiveDays = request.taggedBailAdjustment.days,
            sentenceSequence = 1,
          ),
        )
      }
    }

    return CalculationSourceData(
      sentenceAndOffences = sentences,
      prisonerDetails = PrisonerDetails(bookingId = BOOKING_ID, offenderNo = PERSON, dateOfBirth = request.dateOfBirth),
      bookingAndSentenceAdjustments = AdjustmentsSourceData(adjustments),
      returnToCustodyDate = null,
    )
  }

  companion object {
    private const val BOOKING_ID = -1L
    private const val PERSON = "YJP-UNKNOWN"
    const val PLACEHOLDER_OFFENCE_CODE = "YJP0001"
    private const val NOT_CALCULATED = "not_calculated"
    private const val NOT_ELIGIBLE = "not_eligible"
  }
}
