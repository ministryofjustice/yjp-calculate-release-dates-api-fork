package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller


import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthDtoSentence
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthRemandAdjustment
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YouthTaggedBailAdjustment
import java.time.LocalDate

class ControllerTest : IntegrationTestBase() {

  private val input = YjpInput(
    offenderName = "Test Child",
    dateOfBirth = LocalDate.of(2011, 1, 1),
    erdEligible = true,
    inputIndividualSentences = listOf(YouthDtoSentence(from = LocalDate.of(2026, 6, 29), durationMonths = 11)),
    remandAdjustment = YouthRemandAdjustment(startDate = LocalDate.of(2026, 6, 14)),
    taggedBailAdjustment = YouthTaggedBailAdjustment(days = 3),
  )

  @Test
  fun `calculates YJP DTO dates`() {
    webTestClient.post()
      .uri("/yjp/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .accept(MediaType.APPLICATION_JSON)
      .bodyValue(input)
      .headers(setAuthorisation(roles = listOf("ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW")))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.calculationResult.dates.MTD").isEqualTo("2026-11-24")
      .jsonPath("$.calculationResult.dates.SED").isEqualTo("2027-05-10")
  }

//   @Test
//   fun `rejects a token without the YJP role`() {
//     webTestClient.post()
//       .uri("/yjp/dto/calculations")
//       .contentType(MediaType.APPLICATION_JSON)
//       .bodyValue(input)
//       .headers(setAuthorisation(roles = listOf("ROLE_RELEASE_DATES_CALCULATOR")))
//       .exchange()
//       .expectStatus().isForbidden
//   }

//   @Test
//   fun `rejects a request with no token`() {
//     webTestClient.post()
//       .uri("/yjp/dto/calculations")
//       .contentType(MediaType.APPLICATION_JSON)
//       .bodyValue(input)
//       .exchange()
//       .expectStatus().isUnauthorized
//   }
}