package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth

import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.Validator
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.service.YouthDtoRequestValidator

class YouthDtoCalculationControllerIntTest : IntegrationTestBase() {

  @Autowired
  lateinit var crdsValidators: List<Validator>

  private fun post(body: String, roles: List<String>?): WebTestClient.ResponseSpec {
    val spec = webTestClient.post()
      .uri("/youth/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(body)
    if (roles != null) spec.headers(setAuthorisation(roles = roles))
    return spec.exchange()
  }

  // WebTestClient decodes with Jackson 3, so read the body as text and parse it with the Jackson 2 objectMapper
  private fun WebTestClient.ResponseSpec.json(): JsonNode = objectMapper.readTree(expectBody(String::class.java).returnResult().responseBody!!)

  @Test
  fun `401 with no token`() {
    post(CASE_A, roles = null).expectStatus().isUnauthorized
  }

  @Test
  fun `403 with the wrong role`() {
    post(CASE_A, roles = listOf("ROLE_RELEASE_DATES_CALCULATOR")).expectStatus().isForbidden
  }

  @Test
  fun `200 with the youth role`() {
    val body = post(CASE_A, roles = listOf(YOUTH_ROLE)).expectStatus().isOk.json()
    assertThat(body["effectiveDates"]["mtd"]["data"].asText()).isEqualTo("2026-11-24")
  }

  @Test
  fun `consecutive DTOs, 6 months then 4 months, are combined by the engine into one term`() {
    val body = post(
      """
      {"dateOfBirth":"2011-01-01","erdEligible":true,
       "inputIndividualSentences":[
         {"from":"2026-06-29","durationMonths":6},
         {"from":"2026-06-29","durationMonths":4,"consecutiveToIndex":0}]}
      """.trimIndent(),
      roles = listOf(YOUTH_ROLE),
    ).expectStatus().isOk.json()

    // Engine only (Part 2): no YJP equivalent. 6 + 4 months from 29 June 2026 is 304 days, so a 10-month band (1 month).
    assertThat(body["calculatedTerms"]).hasSize(1)
    assertThat(body["calculatedTerms"][0]["totalDaysInTerm"].asInt()).isEqualTo(304)
    assertThat(body["calculatedTerms"][0]["totalDaysMTD"].asInt()).isEqualTo(152)
    assertThat(body["effectiveDates"]["sled"]["data"].asText()).isEqualTo("2027-04-28")
    assertThat(body["effectiveDates"]["mtd"]["data"].asText()).isEqualTo("2026-11-27")
    assertThat(body["etd"]["metadata"]["status"].asText()).isEqualTo("1_month")
    assertThat(body["etd"]["data"].asText()).isEqualTo("2026-10-27")
    assertThat(body["ltd"]["data"].asText()).isEqualTo("2026-12-27")
    assertThat(body["erd"]["data"].asText()).isEqualTo("2026-10-27")
  }

  @Test
  fun `invalid input gives 400 with errors in YJP wording`() {
    val body = post(
      """
      {"dateOfBirth":"2011-01-01","erdEligible":true,"remandAdjustment":{"name":"remand","startDate":"2026-07-01"},
       "inputIndividualSentences":[
         {"from":"2026-06-29","durationMonths":3},
         {"from":"2026-06-29","durationMonths":25,"consecutiveToIndex":1}]}
      """.trimIndent(),
      roles = listOf(YOUTH_ROLE),
    ).expectStatus().isBadRequest.json()

    assertThat(body["errors"].map { it["path"].asText() to it["message"].asText() }).containsExactlyInAnyOrder(
      "inputIndividualSentences[0].durationMonths" to YouthDtoRequestValidator.SENTENCE_LENGTH_OUT_OF_RANGE,
      "inputIndividualSentences[1].durationMonths" to YouthDtoRequestValidator.SENTENCE_LENGTH_OUT_OF_RANGE,
      "inputIndividualSentences[1].consecutiveToIndex" to YouthDtoRequestValidator.CONSECUTIVE_TO_EARLIER_ONLY,
      "remandAdjustment.startDate" to YouthDtoRequestValidator.REMAND_START_NOT_BEFORE_SENTENCE,
    )
  }

  @Test
  fun `a pre-PCSC DTO with remand is rejected by the shared rule`() {
    val body = post(
      """
      {"dateOfBirth":"2005-01-01","erdEligible":true,"remandAdjustment":{"name":"remand","startDate":"2022-06-01"},
       "inputIndividualSentences":[{"from":"2022-06-27","durationMonths":8}]}
      """.trimIndent(),
      roles = listOf(YOUTH_ROLE),
    ).expectStatus().isBadRequest.json()

    assertThat(body["errors"].map { it["message"].asText() }).containsExactly(YouthDtoRequestValidator.PRE_PCSC_DTO_WITH_DEDUCTIONS)
  }

  @Test
  fun `missing fields and malformed JSON give 400 errors, not the global error handler`() {
    val missing = post("""{"inputIndividualSentences":[]}""", roles = listOf(YOUTH_ROLE))
      .expectStatus().isBadRequest.json()
    assertThat(missing["errors"].map { it["path"].asText() }).containsExactlyInAnyOrder("dateOfBirth", "erdEligible", "inputIndividualSentences")

    val malformed = post("""{"inputIndividualSentences": [""", roles = listOf(YOUTH_ROLE))
      .expectStatus().isBadRequest.json()
    assertThat(malformed["errors"]).hasSize(1)
  }

  @Test
  fun `no youth class is registered as a CRDS Validator bean`() {
    assertThat(crdsValidators).isNotEmpty
    assertThat(crdsValidators.map { it.javaClass.name }.filter { it.contains(".youth.") }).isEmpty()
  }

  companion object {
    private const val YOUTH_ROLE = "ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"
    private val CASE_A = """
      {"offenderName":"Test Child","dateOfBirth":"2011-01-01",
       "remandAdjustment":{"name":"remand","startDate":"2026-06-14"},"taggedBailAdjustment":{"name":"taggedBail","days":3},
       "erdEligible":true,"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}
    """.trimIndent()
  }
}
