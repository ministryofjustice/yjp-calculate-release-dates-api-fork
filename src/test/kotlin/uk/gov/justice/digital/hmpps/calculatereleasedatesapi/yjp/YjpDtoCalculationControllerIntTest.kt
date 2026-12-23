package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp

import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.Validator
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service.YjpDtoRequestValidator

class YjpDtoCalculationControllerIntTest : IntegrationTestBase() {

  @Autowired
  lateinit var crdsValidators: List<Validator>

  private fun post(body: String, roles: List<String>?): WebTestClient.ResponseSpec {
    val spec = webTestClient.post()
      .uri("/yjp/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(body)
    if (roles != null) spec.headers(setAuthorisation(roles = roles))
    return spec.exchange()
  }

  // WebTestClient decodes with Jackson 3, so read the body as text and parse it with the Jackson 2 objectMapper
  private fun WebTestClient.ResponseSpec.json(): JsonNode = objectMapper.readTree(expectBody(String::class.java).returnResult().responseBody!!)

  @Test
  fun `401 with no token`() {
    post(ELEVEN_MONTHS_15_DAYS_REMAND_3_DAYS_TAGGED_BAIL, roles = null).expectStatus().isUnauthorized
  }

  @Test
  fun `403 with the wrong role`() {
    post(ELEVEN_MONTHS_15_DAYS_REMAND_3_DAYS_TAGGED_BAIL, roles = listOf("ROLE_RELEASE_DATES_CALCULATOR")).expectStatus().isForbidden
  }

  @Test
  fun `200 with the YJP role`() {
    val body = post(ELEVEN_MONTHS_15_DAYS_REMAND_3_DAYS_TAGGED_BAIL, roles = listOf(YJP_ROLE)).expectStatus().isOk.json()
    assertThat(body["effectiveDates"]["mtd"]["data"].asText()).isEqualTo("2026-11-24")
  }

  @Test
  fun `the response has the terms before adjustments, the adjustments, and the dates after adjustments`() {
    val body = post(ELEVEN_MONTHS_15_DAYS_REMAND_4_DAYS_TAGGED_BAIL, roles = listOf(YJP_ROLE)).expectStatus().isOk.json()
    println("YJP DTO response: ${objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(body)}")

    assertThat(body.fieldNames().asSequence().toList()).containsExactlyInAnyOrder(
      "calculatedTerms",
      "adjustments",
      "effectiveDates",
      "etd",
      "ltd",
      "erd",
      "unusedAdjustmentDays",
    )
    assertThat(body["unusedAdjustmentDays"].asInt()).isEqualTo(0)

    val term = body["calculatedTerms"][0]
    assertThat(term.fieldNames().asSequence().toList()).containsExactlyInAnyOrder(
      "inputSentence",
      "totalDaysInTerm",
      "totalDaysMTD",
      "sled",
      "mtd",
    )
    assertThat(term["inputSentence"]["from"].asText()).isEqualTo("2026-06-29")
    assertThat(term["inputSentence"]["durationMonths"].asInt()).isEqualTo(11)
    assertThat(term["totalDaysInTerm"].asInt()).isEqualTo(334)
    assertThat(term["totalDaysMTD"].asInt()).isEqualTo(167)
    assertThat(term["sled"]["data"].asText()).isEqualTo("2027-05-28")
    assertThat(term["mtd"]["metadata"]["message"].asText())
      .isEqualTo("167 days (custodial period) from the beginning of the sentence (29 June 2026)")

    val effective = body["effectiveDates"]
    assertThat(effective.fieldNames().asSequence().toList()).containsExactlyInAnyOrder(
      "totalNumberOfRemandAndTaggedBailDays",
      "sled",
      "mtd",
      "TUSED",
    )
    assertThat(effective["totalNumberOfRemandAndTaggedBailDays"].asInt()).isEqualTo(19)
    assertThat(effective["sled"]["data"].asText()).isEqualTo("2027-05-09")
    assertThat(effective["sled"]["metadata"]["message"].asText()).isEqualTo("28 May 2027 minus 19 days")
    assertThat(effective["mtd"]["data"].asText()).isEqualTo("2026-11-23")
    assertThat(effective["mtd"]["metadata"]["status"].asText()).isEqualTo("applied")
    assertThat(effective["TUSED"].isNull).isTrue()
  }

  @Test
  fun `adjustments with remand and tagged bail`() {
    val body = post(ELEVEN_MONTHS_15_DAYS_REMAND_4_DAYS_TAGGED_BAIL, roles = listOf(YJP_ROLE)).expectStatus().isOk.json()

    val adjustments = body["adjustments"]
    assertThat(adjustments["remand"]["startDate"].asText()).isEqualTo("2026-06-14")
    assertThat(adjustments["remand"]["endDate"].asText()).isEqualTo("2026-06-28")
    assertThat(adjustments["remand"]["days"].asInt()).isEqualTo(15)
    assertThat(adjustments["taggedBailDays"].asInt()).isEqualTo(4)
  }

  @Test
  fun `adjustments with tagged bail only have no remand`() {
    val body = post(
      """{"dateOfBirth":"2011-01-01","erdEligible":true,"taggedBailAdjustment":{"name":"taggedBail","days":15},"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}""",
      roles = listOf(YJP_ROLE),
    ).expectStatus().isOk.json()

    assertThat(body["adjustments"].has("remand")).isTrue()
    assertThat(body["adjustments"]["remand"].isNull).isTrue()
    assertThat(body["adjustments"]["taggedBailDays"].asInt()).isEqualTo(15)
    assertThat(body["effectiveDates"]["totalNumberOfRemandAndTaggedBailDays"].asInt()).isEqualTo(15)
  }

  @Test
  fun `adjustments with no remand and no tagged bail`() {
    val body = post(
      """{"dateOfBirth":"2011-01-01","erdEligible":true,"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}""",
      roles = listOf(YJP_ROLE),
    ).expectStatus().isOk.json()

    assertThat(body["adjustments"]["remand"].isNull).isTrue()
    assertThat(body["adjustments"]["taggedBailDays"].asInt()).isEqualTo(0)
    assertThat(body["effectiveDates"]["totalNumberOfRemandAndTaggedBailDays"].asInt()).isEqualTo(0)
    assertThat(body["effectiveDates"]["sled"]["metadata"]["status"].asText()).isEqualTo("no-adjustments-applied")
  }

  @Test
  fun `a transfer date with no date has no dayOfWeek, as in the YJP API`() {
    // 6 months: ETD and LTD aren't calculated. Not ERD eligible: the ERD is not_eligible.
    val body = post(
      """{"dateOfBirth":"2011-01-01","erdEligible":false,"inputIndividualSentences":[{"from":"2026-07-01","durationMonths":6}]}""",
      roles = listOf(YJP_ROLE),
    ).expectStatus().isOk.json()

    listOf("etd", "ltd", "erd").forEach { field ->
      assertThat(body[field]["metadata"].has("dayOfWeek")).describedAs("$field.metadata.dayOfWeek").isFalse()
    }
    assertThat(body["erd"]["metadata"]["message"].asText()).isEqualTo("Not eligible for early release")
    assertThat(body["etd"]["metadata"]["message"].asText()).isEqualTo("Not applicable for DTOs with terms less than 8 months")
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
      roles = listOf(YJP_ROLE),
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
      roles = listOf(YJP_ROLE),
    ).expectStatus().isBadRequest.json()

    assertThat(body["errors"].map { it["path"].asText() to it["message"].asText() }).containsExactlyInAnyOrder(
      "inputIndividualSentences[0].durationMonths" to YjpDtoRequestValidator.SENTENCE_LENGTH_OUT_OF_RANGE,
      "inputIndividualSentences[1].durationMonths" to YjpDtoRequestValidator.SENTENCE_LENGTH_OUT_OF_RANGE,
      "inputIndividualSentences[1].consecutiveToIndex" to YjpDtoRequestValidator.CONSECUTIVE_TO_EARLIER_ONLY,
      "remandAdjustment.startDate" to YjpDtoRequestValidator.REMAND_START_NOT_BEFORE_SENTENCE,
    )
  }

  @Test
  fun `a pre-PCSC DTO with remand is rejected by the shared rule`() {
    val body = post(
      """
      {"dateOfBirth":"2005-01-01","erdEligible":true,"remandAdjustment":{"name":"remand","startDate":"2022-06-01"},
       "inputIndividualSentences":[{"from":"2022-06-27","durationMonths":8}]}
      """.trimIndent(),
      roles = listOf(YJP_ROLE),
    ).expectStatus().isBadRequest.json()

    assertThat(body["errors"].map { it["message"].asText() }).containsExactly(YjpDtoRequestValidator.PRE_PCSC_DTO_WITH_DEDUCTIONS)
  }

  @Test
  fun `tagged bail longer than the custodial period is rejected by the CRDS check`() {
    // A 4 month DTO is released at the 2 month midpoint, so 100 days of tagged bail puts release before the sentence date
    val body = post(
      """{"dateOfBirth":"2011-01-01","erdEligible":true,"taggedBailAdjustment":{"name":"taggedBail","days":100},"inputIndividualSentences":[{"from":"2026-07-01","durationMonths":4}]}""",
      roles = listOf(YJP_ROLE),
    ).expectStatus().isBadRequest.json()

    assertThat(body["errors"].map { it["message"].asText() }).containsExactly("The amount of tagged bail exceeds the custodial period")
  }

  @Test
  fun `missing fields and malformed JSON give 400 errors, not the global error handler`() {
    val missing = post("""{"inputIndividualSentences":[]}""", roles = listOf(YJP_ROLE))
      .expectStatus().isBadRequest.json()
    assertThat(missing["errors"].map { it["path"].asText() }).containsExactlyInAnyOrder("dateOfBirth", "erdEligible", "inputIndividualSentences")

    val malformed = post("""{"inputIndividualSentences": [""", roles = listOf(YJP_ROLE))
      .expectStatus().isBadRequest.json()
    assertThat(malformed["errors"]).hasSize(1)
  }

  @Test
  fun `no YJP class is registered as a CRDS Validator bean`() {
    assertThat(crdsValidators).isNotEmpty
    assertThat(crdsValidators.map { it.javaClass.name }.filter { it.contains(".yjp.") }).isEmpty()
  }

  companion object {
    private const val YJP_ROLE = "ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"
    private val ELEVEN_MONTHS_15_DAYS_REMAND_3_DAYS_TAGGED_BAIL = """
      {"offenderName":"Test Child","dateOfBirth":"2011-01-01",
       "remandAdjustment":{"name":"remand","startDate":"2026-06-14"},"taggedBailAdjustment":{"name":"taggedBail","days":3},
       "erdEligible":true,"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}
    """.trimIndent()
    private val ELEVEN_MONTHS_15_DAYS_REMAND_4_DAYS_TAGGED_BAIL = """
      {"dateOfBirth":"2011-01-01",
       "remandAdjustment":{"name":"remand","startDate":"2026-06-14"},"taggedBailAdjustment":{"name":"taggedBail","days":4},
       "erdEligible":true,"inputIndividualSentences":[{"from":"2026-06-29","durationMonths":11}]}
    """.trimIndent()
  }
}
