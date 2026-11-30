package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockingDetails
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.TestUtil
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.service.BankHolidayService
import uk.gov.justice.hmpps.test.kotlin.auth.JwtAuthorisationHelper
import java.io.File

/*
 * SPIKE test (uncommitted). Calls POST /youth/dto/calculations over HTTP with a test JWT.
 * Datasource points at an unreachable port and downstream API URLs (test-no-db profile)
 * point at ports with nothing listening, so any DB access or outbound call would fail.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test-no-db")
@AutoConfigureWebTestClient
@TestPropertySource(properties = ["spring.datasource.url=jdbc:postgresql://localhost:1/no_db_expected"])
class YouthDtoCalculationControllerSpikeTest {

  @MockitoBean
  private lateinit var bankHolidayService: BankHolidayService

  @Autowired
  private lateinit var webTestClient: WebTestClient

  @Autowired
  private lateinit var jwtAuthHelper: JwtAuthorisationHelper

  private val role = "ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"

  @BeforeEach
  fun setup() {
    whenever(bankHolidayService.getBankHolidays()).thenReturn(TestUtil.defaultBankHolidays())
  }

  private fun post(body: String, roles: List<String>?): WebTestClient.ResponseSpec {
    val spec = webTestClient.post().uri("/youth/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(body)
    if (roles != null) spec.headers(jwtAuthHelper.setAuthorisationHeader(clientId = "yjp-frontend", roles = roles))
    return spec.exchange()
  }

  private val caseA = """
    {"offenderName":"A","dateOfBirth":"2011-01-01",
     "remandAdjustment":{"startDate":"2026-06-14"},"taggedBailAdjustment":{"days":3},
     "erdEligible":true,"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}
  """.trimIndent()

  private val caseD = caseA.replace("\"erdEligible\":true", "\"erdEligible\":false")

  private val consecutive = """
    {"offenderName":"Z","dateOfBirth":"2011-01-01","erdEligible":true,
     "inputIndividualSentences":[{"from":"2026-06-29","durationMonths":6},{"from":"2026-06-29","durationMonths":4,"consecutiveToIndex":0}]}
  """.trimIndent()

  // 18-year-old at sentence date, to see whether the engine/validation reacts to age
  private val adult = caseA.replace("2011-01-01", "2000-01-01")

  @Test
  fun `spike endpoint over HTTP`() {
    val results = mutableMapOf<String, String>()
    results["A"] = post(caseA, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["D_erdFalse"] = post(caseD, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["Z_consecutive"] = post(consecutive, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["adult_dob_2000"] = post(adult, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    val caseF = """{"offenderName":"F","dateOfBirth":"2011-01-01","remandAdjustment":{"startDate":"2026-02-28"},"erdEligible":true,"inputIndividualSentences":[{"from":"2026-05-01","durationMonths":4}]}"""
    val caseG = """{"offenderName":"G","dateOfBirth":"2011-01-01","remandAdjustment":{"startDate":"2025-12-01"},"erdEligible":true,"inputIndividualSentences":[{"from":"2026-05-01","durationMonths":4}]}"""
    val caseI = """{"offenderName":"I","dateOfBirth":"2011-01-01","erdEligible":true,"inputIndividualSentences":[{"from":"2026-04-01","durationMonths":18}]}"""
    results["F_collapsed"] = post(caseF, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["G_collapsedUnused"] = post(caseG, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["I_18m"] = post(caseI, listOf(role)).expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
    results["m3"] = post(caseI.replace("\"durationMonths\":18", "\"durationMonths\":3"), listOf(role)).returnResult(String::class.java).let { "{\"status\":${it.status.value()},\"body\":${it.responseBody.blockFirst() ?: "null"}}" }
    results["m25"] = post(caseI.replace("\"durationMonths\":18", "\"durationMonths\":25"), listOf(role)).returnResult(String::class.java).let { "{\"status\":${it.status.value()},\"body\":${it.responseBody.blockFirst() ?: "null"}}" }
    post(caseA, null).expectStatus().isUnauthorized
    post(caseA, listOf("ROLE_RELEASE_DATES_CALCULATOR")).expectStatus().isForbidden

    val json = "{\n" + results.entries.joinToString(",\n") { "\"${it.key}\":${it.value}" } +
      ",\n\"_bankHolidayServiceInteractions\":${mockingDetails(bankHolidayService).invocations.size}\n}"
    val out = File("build/youth-spike/spike_results.json")
    out.parentFile.mkdirs()
    out.writeText(json)
    println("YOUTH_SPIKE_HTTP_RESULTS\n$json")
    assertThat(results["A"]).contains("\"mtd\":\"2026-11-24\"")
  }

  companion object {
    @JvmStatic
    @DynamicPropertySource
    fun properties(registry: DynamicPropertyRegistry) {
      System.setProperty("aws.region", "eu-west-2")
    }
  }
}
