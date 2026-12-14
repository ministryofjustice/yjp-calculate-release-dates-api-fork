package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment
import java.io.File
import java.time.LocalDate

class ControllerTest : IntegrationTestBase() {

  private val defaultInput = YjpInput(
    offenderName = "Test Child",
    dateOfBirth = LocalDate.of(2011, 1, 1),
    erdEligible = true,
    inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
    remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
    taggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
  )

  private fun postRequest(
    input: YjpInput,
    printAs: String? = null,
  ): JsonNode {
    val bodySpec = webTestClient.post()
      .uri("/yjp/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .accept(MediaType.APPLICATION_JSON)
      .bodyValue(input)
      .headers(
        setAuthorisation(
          roles = listOf("ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"),
        ),
      )
      .exchange()
      .expectStatus().isOk
      .expectBody()

    if (printAs != null) {
      bodySpec.print(printAs)
    }

    val bytes = bodySpec.returnResult().responseBody!!
    return objectMapper.readTree(bytes)
  }

  private fun WebTestClient.BodyContentSpec.print(
    filename: String,
  ): WebTestClient.BodyContentSpec = consumeWith { response ->
    val json = response.responseBody!!
      .toString(Charsets.UTF_8)

    val prettyJson = objectMapper
      .writerWithDefaultPrettyPrinter()
      .writeValueAsString(objectMapper.readTree(json))

    println(prettyJson)

    File("build/test-output/$filename.json").apply {
      parentFile.mkdirs()
      writeText(prettyJson)
    }
  }

  @Test
  fun `calculates YJP DTO dates`() {
    val response = postRequest(defaultInput, printAs = "yjp-dto")
    val dates = response["calculationResult"]["dates"]

    assertThat(dates["MTD"].asText()).isEqualTo("2026-11-24")
    assertThat(dates["SED"].asText()).isEqualTo("2027-05-10")
  }

  @Nested
  inner class Adjustments {
    private val baseInput = YjpInput(
      offenderName = "Test Offender",
      dateOfBirth = LocalDate.of(2020, 12, 8),
      erdEligible = true,
      inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
    )

    @Test
    fun `no adjustments`() {
      val response = postRequest(baseInput, printAs = "yjp-no-adjustments")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-12-12")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-28")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-11-12")
      assertThat(dates["LTD"].asText()).isEqualTo("2027-01-12")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-05-28")
    }

    @Test
    fun `zero days remand and zero days tagged bail`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 29)),
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 0),
      )

      val response = postRequest(input, printAs = "yjp-zero-adjustments")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-12-12")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-28")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-11-12")
      assertThat(dates["LTD"].asText()).isEqualTo("2027-01-12")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-05-28")
    }

    @Test
    fun `remand only`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
      )

      val response = postRequest(input, printAs = "yjp-remand-only")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-11-27")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-13")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-10-27")
      assertThat(dates["LTD"].asText()).isEqualTo("2026-12-27")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-05-28")
    }

    @Test
    fun `tagged bail only`() {
      val input = baseInput.copy(
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 15),
      )

      val response = postRequest(input, printAs = "yjp-tagged-bail-only")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-11-27")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-13")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-10-27")
      assertThat(dates["LTD"].asText()).isEqualTo("2026-12-27")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-05-28")
    }

    @Test
    fun `combined remand and tagged bail`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)), // 15 days
        taggedBailAdjustment = YouthTaggedBailAdjustment(days = 4),
      )

      val response = postRequest(input, printAs = "yjp-combined-remand-and-tagged-bail")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-11-23")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-09")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-10-23")
      assertThat(dates["LTD"].asText()).isEqualTo("2026-12-23")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-05-28")
    }
  }

  @Nested
  inner class TermBoundariesAndEarlyRelease {
    private val baseInput = YjpInput(
      offenderName = "Test Offender",
      dateOfBirth = LocalDate.of(2020, 12, 8),
      erdEligible = true,
    )

    @Test
    fun `7 months does not calculate ETD, LTD, or ERD`() {
      val input = baseInput.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 7)),
      )

      val response = postRequest(input, printAs = "yjp-7-months-no-early-release")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-10-13")
      assertThat(dates["SED"].asText()).isEqualTo("2027-01-28")
      assertThat(dates.has("ETD")).isFalse()
      assertThat(dates.has("LTD")).isFalse()
      assertThat(dates.has("ERSED")).isFalse()
    }

    @Test
    fun `8 months calculates ETD, LTD, and ERD`() {
      val input = baseInput.copy(
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 8)),
      )

      val response = postRequest(input, printAs = "yjp-8-months-with-early-release")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-10-29")
      assertThat(dates["SED"].asText()).isEqualTo("2027-02-28")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-09-29")
      assertThat(dates["LTD"].asText()).isEqualTo("2026-11-29")
      assertThat(dates["ESED"].asText()).isEqualTo("2027-02-28")
    }

    @Test
    fun `11 months not ERD eligible omits ERD`() {
      val input = baseInput.copy(
        erdEligible = false,
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
      )

      val response = postRequest(input, printAs = "yjp-11-months-not-erd-eligible")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-12-12")
      assertThat(dates["SED"].asText()).isEqualTo("2027-05-28")
      assertThat(dates["ETD"].asText()).isEqualTo("2026-11-12")
      assertThat(dates["LTD"].asText()).isEqualTo("2027-01-12")
      assertThat(dates.has("ERD")).isFalse()
    }
  }

  @Nested
  inner class CollapsedDates {
    private val baseInput = YjpInput(
      offenderName = "Test Offender",
      dateOfBirth = LocalDate.of(2020, 12, 8),
      erdEligible = true,
      inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 4)),
    )

    @Test
    fun `MTD collapses when adjustments exceed custodial period`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 3, 23)), // 70 days
      )

      val response = postRequest(input, printAs = "yjp-mtd-collapsed")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-06-01")
      assertThat(dates["SED"].asText()).isEqualTo("2026-07-31")
    }

    @Test
    fun `both MTD and SED collapse when adjustments exceed full term`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 27)), // 125 days
      )

      val response = postRequest(input, printAs = "yjp-mtd-and-sed-collapsed")
      val dates = response["calculationResult"]["dates"]

      assertThat(dates["MTD"].asText()).isEqualTo("2026-06-01")
      assertThat(dates["SED"].asText()).isEqualTo("2026-07-31")
    }

    @Test
    fun `9 months with collapsed MTD suppresses ETD and LTD`() {
      val input = baseInput.copy(
        remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 1, 1)), // 151 days
        inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 1), durationMonths = 9)),
      )
      val response = postRequest(input, printAs = "yjp-9-months-mtd-collapsed")
      val dates = response["calculationResult"]["dates"]
      assertThat(dates["MTD"].asText()).isEqualTo("2026-06-01")
      assertThat(dates["SED"].asText()).isEqualTo("2026-10-14")
      assertThat(dates.has("ETD")).isFalse()
      assertThat(dates.has("LTD")).isFalse()
    }
  }

  /*
Leap-year calculations - Effect it has on dates
End-of-month calculation	eg 31 Jan
No sentences
Invalid duration - for later validation
Invalid remand, eg Remand starts after - for later validation
   */
}
