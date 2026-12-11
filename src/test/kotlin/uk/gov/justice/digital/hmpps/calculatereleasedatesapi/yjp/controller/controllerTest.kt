package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller


import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment
import java.time.LocalDate
import java.io.File
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.test.web.reactive.server.WebTestClient

class ControllerTest : IntegrationTestBase() {

  private val defaultInput = YjpInput(
    offenderName = "Test Child",
    dateOfBirth = LocalDate.of(2011, 1, 1),
    erdEligible = true,
    inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
    remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
    taggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
  )
  
  private val customInput = defaultInput.copy(
    inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 18)),
  )
  
  private fun postRequest(input: YjpInput): WebTestClient.BodyContentSpec = webTestClient.post()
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
      
      
  private fun WebTestClient.BodyContentSpec.print(
    filename: String,
  ): WebTestClient.BodyContentSpec =
    consumeWith { response ->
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
    postRequest(defaultInput)
      .jsonPath("$.calculationResult.dates.MTD")
      .isEqualTo("2026-11-24")
      .jsonPath("$.calculationResult.dates.SED")
      .isEqualTo("2027-05-10")
      .print("build/test-output/yjp-dto.json")
  }
  
  @Test
  fun `test offender sentenced to 18 months`() {
    postRequest(customInput)
      .jsonPath("$.calculationResult.sentencesImpactingFinalReleaseDate.length()")
      .isEqualTo(1)
      .jsonPath("$.calculationResult.sentencesImpactingFinalReleaseDate[0].type")
      .isEqualTo("DetentionAndTrainingOrderSentence")
      .jsonPath("$.calculationResult.sentencesImpactingFinalReleaseDate[0].duration.durationElements.Months")
      .isEqualTo(18)
      .print("build/test-output/yjp-dto-18months.json")
  }
}