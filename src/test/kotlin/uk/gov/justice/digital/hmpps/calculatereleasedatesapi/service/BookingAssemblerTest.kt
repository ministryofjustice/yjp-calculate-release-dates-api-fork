package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.adjustmentsapi.model.AdjustmentDto
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.adjustmentsapi.model.UnlawfullyAtLargeDto
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.AdjustmentType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.SentenceType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.AdjustmentAdditionalInfo
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.ExternalSentenceId
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.SentenceAndOffenceWithReleaseArrangements
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.OffenderOffence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.external.SentenceTerms
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import java.time.temporal.ChronoUnit.MONTHS
import java.time.temporal.ChronoUnit.WEEKS
import java.time.temporal.ChronoUnit.YEARS

class BookingAssemblerTest {

  @ParameterizedTest
  @CsvSource("1234,1", "1234,7", "-1,1", "987654321,42")
  fun `sentenceId gives the same UUID as generateUUIDForSentence`(bookingId: Long, sequence: Int) {
    assertThat(BookingAssembler.sentenceId("$bookingId-$sequence")).isEqualTo(generateUUIDForSentence(bookingId, sequence))
  }

  @Test
  fun `dtoSentence links a consecutive sentence by key`() {
    val first = BookingAssembler.dtoSentence(DtoSentenceInput("term-0", SENTENCE_DATE, months(6)))
    val second = BookingAssembler.dtoSentence(DtoSentenceInput("term-1", SENTENCE_DATE, months(4), consecutiveToKey = "term-0"))

    assertThat(first.consecutiveSentenceUUIDs).isEmpty()
    assertThat(second.consecutiveSentenceUUIDs).containsExactly(first.identifier)
    assertThat(first.identifier).isEqualTo(BookingAssembler.sentenceId("term-0"))
  }

  @Test
  fun `deductionFor sets appliesToSentencesFrom to the sentence date`() {
    val deduction = BookingAssembler.deductionFor(SENTENCE_DATE, 15, from = SENTENCE_DATE.minusDays(15), to = SENTENCE_DATE.minusDays(1))

    assertThat(deduction).isEqualTo(
      Adjustment(
        appliesToSentencesFrom = SENTENCE_DATE,
        numberOfDays = 15,
        fromDate = SENTENCE_DATE.minusDays(15),
        toDate = SENTENCE_DATE.minusDays(1),
        additionalInfo = AdjustmentAdditionalInfo.NoAdjustmentAdditionalInfo,
      ),
    )
  }

  // NOMIS route parity: the DTO built by transform() equals the one the pre-change code built inline
  @Test
  fun `NOMIS DTO transform is unchanged, including years, weeks and days and the consecutive link`() {
    val terms = SentenceTerms(years = 1, months = 2, weeks = 3, days = 4)
    val nomis = nomisDto(sequence = 2, consecutiveToSequence = 1, terms = terms)

    val actual = transform(nomis)

    val expectedAsBuiltBeforeTheChange = DetentionAndTrainingOrderSentence(
      sentencedAt = SENTENCE_DATE,
      duration = Duration(mapOf(DAYS to 4L, WEEKS to 3L, MONTHS to 2L, YEARS to 1L)),
      offence = Offence(committedAt = SENTENCE_DATE.minusDays(2), offenceCode = "TH68001"),
      identifier = generateUUIDForSentence(BOOKING_ID, 2),
      consecutiveSentenceUUIDs = listOf(generateUUIDForSentence(BOOKING_ID, 1)),
      caseSequence = 3,
      lineSequence = 4,
      externalSentenceId = ExternalSentenceId(2, BOOKING_ID),
      caseReference = "CASE1",
      recall = null,
    )
    assertThat(actual).isInstanceOf(DetentionAndTrainingOrderSentence::class.java)
    assertThat(actual).isEqualTo(expectedAsBuiltBeforeTheChange)
    assertThat(actual.identifier).isEqualTo(generateUUIDForSentence(BOOKING_ID, 2))
  }

  @Test
  fun `NOMIS DTO transform with no consecutive link and no terms is unchanged`() {
    val actual = transform(nomisDto(sequence = 1, consecutiveToSequence = null, terms = null))

    assertThat(actual.consecutiveSentenceUUIDs).isEmpty()
    assertThat((actual as DetentionAndTrainingOrderSentence).duration)
      .isEqualTo(Duration(mapOf(DAYS to 0L, WEEKS to 0L, MONTHS to 0L, YEARS to 0L)))
  }

  // NOMIS route parity: adjustments are built exactly as before
  @Test
  fun `NOMIS adjustments are unchanged - sentence-linked, booking-level fallback and UAL info`() {
    val sentence = nomisDto(sequence = 1, consecutiveToSequence = null, terms = SentenceTerms(months = 11))
    val remandFrom = SENTENCE_DATE.minusDays(15)
    val ualFrom = LocalDate.of(2026, 9, 1)
    val source = listOf(
      AdjustmentDto(person = "A1234AA", adjustmentType = AdjustmentDto.AdjustmentType.REMAND, bookingId = BOOKING_ID, sentenceSequence = 1, fromDate = remandFrom, toDate = SENTENCE_DATE.minusDays(1), effectiveDays = 15),
      AdjustmentDto(person = "A1234AA", adjustmentType = AdjustmentDto.AdjustmentType.TAGGED_BAIL, bookingId = BOOKING_ID, sentenceSequence = 1, effectiveDays = 3),
      AdjustmentDto(
        person = "A1234AA",
        adjustmentType = AdjustmentDto.AdjustmentType.UNLAWFULLY_AT_LARGE,
        bookingId = BOOKING_ID,
        fromDate = ualFrom,
        toDate = ualFrom.plusDays(9),
        effectiveDays = 10,
        unlawfullyAtLarge = UnlawfullyAtLargeDto(type = UnlawfullyAtLargeDto.Type.ESCAPE),
      ),
      // Linked to a sentence that isn't on the booking: filtered out, as before
      AdjustmentDto(person = "A1234AA", adjustmentType = AdjustmentDto.AdjustmentType.REMAND, bookingId = BOOKING_ID, sentenceSequence = 99, fromDate = remandFrom, effectiveDays = 5),
    )

    val adjustments = transform(source, listOf(sentence))

    assertThat(adjustments.getOrEmptyList(AdjustmentType.REMAND)).containsExactly(
      Adjustment(appliesToSentencesFrom = SENTENCE_DATE, numberOfDays = 15, fromDate = remandFrom, toDate = SENTENCE_DATE.minusDays(1)),
    )
    assertThat(adjustments.getOrEmptyList(AdjustmentType.TAGGED_BAIL)).containsExactly(
      Adjustment(appliesToSentencesFrom = SENTENCE_DATE, numberOfDays = 3),
    )
    assertThat(adjustments.getOrEmptyList(AdjustmentType.UNLAWFULLY_AT_LARGE)).containsExactly(
      Adjustment(
        appliesToSentencesFrom = ualFrom,
        numberOfDays = 10,
        fromDate = ualFrom,
        toDate = ualFrom.plusDays(9),
        additionalInfo = AdjustmentAdditionalInfo.UALAdjustmentAdditionalInfo(UnlawfullyAtLargeDto.Type.ESCAPE),
      ),
    )
  }

  @ParameterizedTest
  @CsvSource(
    "DetentionAndTrainingOrder,2022-06-27,true,true",
    "DetentionAndTrainingOrder,2022-06-28,true,false",
    "DetentionAndTrainingOrder,2022-06-27,false,false",
    "StandardDeterminate,2022-06-27,true,false",
  )
  fun `isPrePcscDtoWithDeductions`(sentenceType: SentenceType, sentenceDate: LocalDate, hasDeductions: Boolean, expected: Boolean) {
    assertThat(isPrePcscDtoWithDeductions(sentenceType, sentenceDate, hasDeductions)).isEqualTo(expected)
  }

  private fun months(n: Long) = Duration(mapOf(MONTHS to n))

  private fun nomisDto(sequence: Int, consecutiveToSequence: Int?, terms: SentenceTerms?) = SentenceAndOffenceWithReleaseArrangements(
    bookingId = BOOKING_ID,
    sentenceSequence = sequence,
    lineSequence = 4,
    caseSequence = 3,
    consecutiveToSequence = consecutiveToSequence,
    sentenceStatus = "A",
    sentenceCategory = "2020",
    sentenceCalculationType = "DTO",
    sentenceTypeDescription = "Detention and training order",
    sentenceDate = SENTENCE_DATE,
    terms = listOfNotNull(terms),
    offence = OffenderOffence(
      offenderChargeId = 1L,
      offenceStartDate = SENTENCE_DATE.minusDays(3),
      offenceEndDate = SENTENCE_DATE.minusDays(2),
      offenceCode = "TH68001",
      offenceDescription = "Theft",
    ),
    caseReference = "CASE1",
    courtId = null,
    courtDescription = null,
    courtTypeCode = null,
    fineAmount = null,
  )

  companion object {
    private const val BOOKING_ID = 123456L
    private val SENTENCE_DATE: LocalDate = LocalDate.of(2026, 6, 29)
  }
}
