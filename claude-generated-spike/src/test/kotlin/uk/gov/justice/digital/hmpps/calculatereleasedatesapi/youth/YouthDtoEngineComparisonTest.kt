package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth

import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockingDetails
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.TestUtil
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.enumerations.AdjustmentType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Adjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Booking
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.CalculationUserInputs
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.DetentionAndTrainingOrderSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Duration
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.model.Offender
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.BankHolidayService
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.CalculationService
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/*
 * SPIKE harness (uncommitted). Builds an engine Booking per case and calls
 * CalculationService.calculateReleaseDates directly, as RelevantRemandService does.
 * Datasource points at an unreachable port so any DB access would fail loudly.
 */
@SpringBootTest
@ActiveProfiles("test-no-db")
@TestPropertySource(properties = ["spring.datasource.url=jdbc:postgresql://localhost:1/no_db_expected"])
class YouthDtoEngineComparisonTest {

  @MockitoBean
  private lateinit var bankHolidayService: BankHolidayService

  @Autowired
  private lateinit var calculationService: CalculationService

  data class Case(
    val name: String,
    val from: LocalDate,
    val months: Long,
    val remandStart: LocalDate?,
    val taggedBailDays: Int,
  )

  private val dateOfBirth = LocalDate.of(2011, 1, 1)

  private val cases = listOf(
    Case("A_user_11m", LocalDate.of(2026, 6, 29), 11, LocalDate.of(2026, 6, 14), 3),
    Case("B_20m_twoMonth", LocalDate.of(2026, 3, 10), 20, LocalDate.of(2026, 2, 20), 5),
    Case("C_6m_under8", LocalDate.of(2026, 7, 1), 6, LocalDate.of(2026, 6, 21), 0),
    Case("D_11m_erdFalse", LocalDate.of(2026, 6, 29), 11, LocalDate.of(2026, 6, 14), 3),
    Case("E_12m_noAdj", LocalDate.of(2026, 1, 15), 12, null, 0),
    Case("F_4m_collapsed", LocalDate.of(2026, 5, 1), 4, LocalDate.of(2026, 2, 28), 0),
    Case("G_4m_collapsedUnused", LocalDate.of(2026, 5, 1), 4, LocalDate.of(2025, 12, 1), 0),
    Case("H_24m_max", LocalDate.of(2026, 2, 1), 24, LocalDate.of(2026, 1, 2), 10),
    Case("I_18m_boundary", LocalDate.of(2026, 4, 1), 18, null, 0),
  )

  private fun dto(from: LocalDate, months: Long, id: UUID = UUID.randomUUID(), consecutiveTo: List<UUID> = emptyList()) = DetentionAndTrainingOrderSentence(
    offence = Offence(committedAt = from.minusDays(1), offenceCode = "YJP0001"),
    duration = Duration(mapOf(ChronoUnit.MONTHS to months)),
    sentencedAt = from,
    identifier = id,
    consecutiveSentenceUUIDs = consecutiveTo,
    caseSequence = 1,
    lineSequence = 1,
  )

  private fun adjustments(from: LocalDate, remandStart: LocalDate?, taggedBailDays: Int): Adjustments {
    val adjustments = Adjustments()
    if (remandStart != null) {
      val days = ChronoUnit.DAYS.between(remandStart, from).toInt()
      if (days > 0) {
        adjustments.addAdjustment(AdjustmentType.REMAND, Adjustment(appliesToSentencesFrom = from, numberOfDays = days, fromDate = remandStart, toDate = from.minusDays(1)))
      }
    }
    if (taggedBailDays > 0) {
      adjustments.addAdjustment(AdjustmentType.TAGGED_BAIL, Adjustment(appliesToSentencesFrom = from, numberOfDays = taggedBailDays))
    }
    return adjustments
  }

  private fun run(name: String, booking: Booking): String = try {
    val output = calculationService.calculateReleaseDates(booking, CalculationUserInputs(), calculateSentenceLevelDates = false)
    val sentenceInfo = output.sentences.joinToString(",") {
      val sc = it.sentenceCalculation
      """{"type":"${it.javaClass.simpleName}","daysToExpiry":${sc.numberOfDaysToSentenceExpiryDate},"daysToRelease":${sc.numberOfDaysToDeterminateReleaseDate},"unadjustedExpiry":"${sc.unadjustedExpiryDate}","unadjustedRelease":"${sc.unadjustedDeterminateReleaseDate}","deductions":${sc.adjustments.deductions}}"""
    }
    val dates = output.calculationResult.dates.entries.sortedBy { it.key }.joinToString(",") { "\"${it.key}\":\"${it.value}\"" }
    """"$name":{"dates":{$dates},"effectiveSentenceLength":"${output.calculationResult.effectiveSentenceLength}","sentences":[$sentenceInfo]}"""
  } catch (e: Exception) {
    """"$name":{"error":"${e.javaClass.name}: ${e.message?.replace("\"", "'")}"}"""
  }

  @Test
  fun `run YJP comparison cases and DTO-after-DTO through the engine`() {
    org.mockito.kotlin.whenever(bankHolidayService.getBankHolidays()).thenReturn(TestUtil.defaultBankHolidays())
    val results = cases.map { c ->
      val booking = Booking(
        offender = Offender(reference = "YJP-${c.name}", dateOfBirth = dateOfBirth),
        sentences = listOf(dto(c.from, c.months)),
        adjustments = adjustments(c.from, c.remandStart, c.taggedBailDays),
      )
      run(c.name, booking)
    }.toMutableList()

    // Part 2: DTO 6 months then a consecutive DTO 4 months, same sentence date, no adjustments
    val firstId = UUID.randomUUID()
    val sentenceDate = LocalDate.of(2026, 6, 29)
    val consecutive = Booking(
      offender = Offender(reference = "YJP-consecutive", dateOfBirth = dateOfBirth),
      sentences = listOf(
        dto(sentenceDate, 6, firstId),
        dto(sentenceDate, 4, consecutiveTo = listOf(firstId)).copy(lineSequence = 2),
      ),
    )
    results += run("Z_consecutive_6m_then_4m", consecutive)
    // Same, with the user's remand (15 days) and tagged bail (3 days)
    val firstId2 = UUID.randomUUID()
    val consecutiveAdj = Booking(
      offender = Offender(reference = "YJP-consecutive-adj", dateOfBirth = dateOfBirth),
      sentences = listOf(
        dto(sentenceDate, 6, firstId2),
        dto(sentenceDate, 4, consecutiveTo = listOf(firstId2)).copy(lineSequence = 2),
      ),
      adjustments = adjustments(sentenceDate, LocalDate.of(2026, 6, 14), 3),
    )
    results += run("Z_consecutive_6m_then_4m_withAdj", consecutiveAdj)

    val json = "{\n" + results.joinToString(",\n") + ",\n\"_bankHolidayServiceInteractions\":${mockingDetails(bankHolidayService).invocations.size}\n}"
    val out = File("build/youth-spike/engine_results.json")
    out.parentFile.mkdirs()
    out.writeText(json)
    println("YOUTH_SPIKE_ENGINE_RESULTS\n$json")
  }

  companion object {
    @JvmStatic
    @DynamicPropertySource
    fun properties(registry: DynamicPropertyRegistry) {
      System.setProperty("aws.region", "eu-west-2")
    }
  }
}
