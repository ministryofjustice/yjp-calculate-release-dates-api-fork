package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import com.fasterxml.jackson.databind.JsonNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller.ControllerTestFixtures.Adjustments
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import java.io.File
import java.time.LocalDate

class ControllerTest : IntegrationTestBase() {

  private fun postCalculation(input: YjpInput, outputFilename: String): JsonNode {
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

    bodySpec.print(outputFilename, input)

    val bytes = bodySpec.returnResult().responseBody!!

    return objectMapper.readTree(bytes)["calculationResult"]["dates"]
  }

  private fun WebTestClient.BodyContentSpec.print(
    filename: String,
    input: YjpInput,
  ): WebTestClient.BodyContentSpec = consumeWith { response ->
    val responseJson = response.responseBody!!
      .toString(Charsets.UTF_8)

    val combinedNode = objectMapper.createObjectNode().apply {
      set<JsonNode>("input", objectMapper.valueToTree(input))
      set<JsonNode>("output", objectMapper.readTree(responseJson))
    }

    val prettyJson = objectMapper
      .writerWithDefaultPrettyPrinter()
      .writeValueAsString(combinedNode)

    println(prettyJson)

    File("build/test-output/$filename.json").apply {
      parentFile.mkdirs()
      writeText(prettyJson)
    }
  }

  @Nested
  inner class AdjustmentsTests {

    @Test
    fun `no adjustments`() {
      val testInput = Adjustments.noAdjustmentsInput
      val printAs = "yjp-no-adjustments"
      val calculationResult = postCalculation(testInput, printAs)

      val expectedYjpOutput = Adjustments.noAdjustmentsExpected
      val expectedCalculatedTerms = expectedYjpOutput.calculatedTerms!!.first()
      val expectedDatesPastAdj = expectedYjpOutput.effectiveDatesPastAdjustments!!.first().pastEffectiveDates!!

      assertThat(LocalDate.parse(calculationResult["MTD"].asText())).isEqualTo(expectedCalculatedTerms.mtd)
      assertThat(LocalDate.parse(calculationResult["SED"].asText())).isEqualTo(expectedCalculatedTerms.sled)
      assertThat(LocalDate.parse(calculationResult["ETD"].asText())).isEqualTo(expectedYjpOutput.etd)
      assertThat(LocalDate.parse(calculationResult["LTD"].asText())).isEqualTo(expectedYjpOutput.ltd)
      assertThat(LocalDate.parse(calculationResult["ESED"].asText())).isEqualTo(expectedDatesPastAdj.sled)
    }

    //   @Test
    //   fun `remand only`() {
    //     val printAs = "yjp-remand-only"
    //     val testInput = Adjustments.noAdjustmentsInput
    //     val dates = postCalculation(testInput, printAs)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testInput.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates["ETD"].asText()).isEqualTo(testCase.expected.etd)
    //     assertThat(dates["LTD"].asText()).isEqualTo(testCase.expected.ltd)
    //     assertThat(dates["ESED"].asText()).isEqualTo(testCase.expected.esed)
    //   }

    //   @Test
    //   fun `tagged bail only`() {
    //     val testCase = Adjustments.taggedBailOnly
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates["ETD"].asText()).isEqualTo(testCase.expected.etd)
    //     assertThat(dates["LTD"].asText()).isEqualTo(testCase.expected.ltd)
    //     assertThat(dates["ESED"].asText()).isEqualTo(testCase.expected.esed)
    //   }

    //   @Test
    //   fun `combined remand and tagged bail`() {
    //     val testCase = Adjustments.combinedRemandAndTaggedBail
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates["ETD"].asText()).isEqualTo(testCase.expected.etd)
    //     assertThat(dates["LTD"].asText()).isEqualTo(testCase.expected.ltd)
    //     assertThat(dates["ESED"].asText()).isEqualTo(testCase.expected.esed)
    //   }
    // }

    // @Nested
    // inner class TermBoundariesAndEarlyReleaseTests {
    //   @Test
    //   fun `7 months does not calculate ETD, LTD, or ERD`() {
    //     val testCase = TermBoundariesAndEarlyRelease.sevenMonthsNoEarlyRelease
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates.has("ETD")).isFalse()
    //     assertThat(dates.has("LTD")).isFalse()
    //     assertThat(dates.has("ERSED")).isFalse()
    //   }

    //   @Test
    //   fun `8 months calculates ETD, LTD, and ERD`() {
    //     val testCase = TermBoundariesAndEarlyRelease.eightMonthsWithEarlyRelease
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates["ETD"].asText()).isEqualTo(testCase.expected.etd)
    //     assertThat(dates["LTD"].asText()).isEqualTo(testCase.expected.ltd)
    //     assertThat(dates["ESED"].asText()).isEqualTo(testCase.expected.esed)
    //   }

    //   @Test
    //   fun `11 months not ERD eligible omits ERD`() {
    //     val testCase = TermBoundariesAndEarlyRelease.elevenMonthsNotErdEligible
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates["ETD"].asText()).isEqualTo(testCase.expected.etd)
    //     assertThat(dates["LTD"].asText()).isEqualTo(testCase.expected.ltd)
    //     assertThat(dates.has("ERD")).isFalse()
    //   }
    // }

    // @Nested
    // inner class CollapsedDatesTests {

    //   @Test
    //   fun `MTD collapses when adjustments exceed custodial period`() {
    //     val testCase = CollapsedDates.mtdCollapsed
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //   }

    //   @Test
    //   fun `both MTD and SED collapse when adjustments exceed full term`() {
    //     val testCase = CollapsedDates.mtdAndSedCollapsed
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //   }

    //   @Test
    //   fun `9 months with collapsed MTD suppresses ETD and LTD`() {
    //     val testCase = CollapsedDates.nineMonthsMtdCollapsed
    //     val dates = postCalculation(testCase)

    //     assertThat(dates["MTD"].asText()).isEqualTo(testCase.expected.mtd)
    //     assertThat(dates["SED"].asText()).isEqualTo(testCase.expected.sed)
    //     assertThat(dates.has("ETD")).isFalse()
    //     assertThat(dates.has("LTD")).isFalse()
    //   }
  }
}
