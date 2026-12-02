package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.integration.IntegrationTestBase
import java.io.File

/**
 * Parity with the current YJP API (the source of truth).
 *
 * The expected values in src/test/resources/test_data/youth/case-*.json were captured by running a local build of
 * yjb-platform apps/api (POST /calculations). Known mismatches are asserted as EXPECTED differences, tagged with their
 * id from the design proposal (§6). Any other difference fails the test, and so does an expected mismatch that goes away.
 */
class YouthDtoParityTest : IntegrationTestBase() {

  @Test
  fun `youth endpoint matches the YJP API except for the known mismatches`() {
    val rows = CASES.flatMap { caseId -> compare(caseId) }
    writeReport(rows)

    val unexpectedDifferences = rows.filter { !it.matches && it.mismatchId == null }
    val expectedMismatchesThatMatched = rows.filter { it.matches && it.mismatchId != null }
    assertThat(unexpectedDifferences).describedAs("unexpected differences from the YJP API").isEmpty()
    assertThat(expectedMismatchesThatMatched).describedAs("known mismatches that now match: update EXPECTED_MISMATCHES and §6").isEmpty()
    assertThat(rows.filter { it.mismatchId != null }.map { it.caseId to it.field }.toSet()).isEqualTo(EXPECTED_MISMATCHES.keys)
  }

  private fun compare(caseId: String): List<Row> {
    val fixture = objectMapper.readTree(File("$FIXTURES/case-$caseId.json"))
    val yjp = fixture["yjpApiResponse"]
    val request = (fixture["request"].deepCopy<JsonNode>() as ObjectNode).put("dateOfBirth", DATE_OF_BIRTH)

    val crds = webTestClient.post()
      .uri("/youth/dto/calculations")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(objectMapper.writeValueAsString(request))
      .headers(setAuthorisation(roles = listOf(YOUTH_ROLE)))
      .exchange()
      .expectStatus().isOk
      .json()

    return FIELDS.map { (field, path) ->
      val expected = yjpValue(yjp, path)
      val actual = crdsValue(crds, path)
      Row(caseId, field, expected, actual, EXPECTED_MISMATCHES[caseId to field])
    }
  }

  // WebTestClient decodes with Jackson 3, so read the body as text and parse it with the Jackson 2 objectMapper
  private fun WebTestClient.ResponseSpec.json(): JsonNode = objectMapper.readTree(expectBody(String::class.java).returnResult().responseBody!!)

  // The YJP API writes 0 for a transfer date it didn't calculate; the youth endpoint writes null
  private fun yjpValue(node: JsonNode, path: List<String>): String? = at(node, path)?.let { if (it.isNumber && it.asInt() == 0 && path.last() == "data") null else it.asText() }

  private fun crdsValue(node: JsonNode, path: List<String>): String? = at(node, path)?.takeUnless { it.isNull }?.asText()

  private fun at(node: JsonNode, path: List<String>): JsonNode? = path.fold(node as JsonNode?) { n, key -> key.toIntOrNull()?.let { n?.get(it) } ?: n?.get(key) }

  private fun writeReport(rows: List<Row>) {
    val out = File("build/youth-parity/parity-results.md")
    out.parentFile.mkdirs()
    out.writeText(
      "| Case | Field | YJP API | CRDS youth | Result |\n|---|---|---|---|---|\n" +
        rows.joinToString("\n") { "| ${it.caseId} | ${it.field} | ${it.expected} | ${it.actual} | ${it.result()} |" } + "\n",
    )
    println("YOUTH_PARITY_RESULTS\n${out.readText()}")
  }

  data class Row(val caseId: String, val field: String, val expected: String?, val actual: String?, val mismatchId: String?) {
    val matches = expected == actual
    fun result() = when {
      matches && mismatchId == null -> "match"
      matches -> "MATCH, but $mismatchId was expected"
      mismatchId != null -> "expected difference ($mismatchId)"
      else -> "UNEXPECTED DIFFERENCE"
    }
  }

  companion object {
    private const val FIXTURES = "src/test/resources/test_data/youth"
    private const val YOUTH_ROLE = "ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"
    private const val DATE_OF_BIRTH = "2011-01-01"
    private val CASES = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I")

    private val FIELDS: List<Pair<String, List<String>>> = listOf(
      "term.totalDaysInTerm" to listOf("calculatedTerms", "0", "totalDaysInTerm"),
      "term.totalDaysMTD" to listOf("calculatedTerms", "0", "totalDaysMTD"),
      "term.sled" to listOf("calculatedTerms", "0", "sled", "data"),
      "term.mtd" to listOf("calculatedTerms", "0", "mtd", "data"),
      "effective.totalRemandAndTaggedBailDays" to listOf("effectiveDates", "totalNumberOfRemandAndTaggedBailDays"),
      "effective.sled" to listOf("effectiveDates", "sled", "data"),
      "effective.mtd" to listOf("effectiveDates", "mtd", "data"),
      "etd" to listOf("etd", "data"),
      "etd.status" to listOf("etd", "metadata", "status"),
      "ltd" to listOf("ltd", "data"),
      "ltd.status" to listOf("ltd", "metadata", "status"),
      "erd" to listOf("erd", "data"),
      "erd.status" to listOf("erd", "metadata", "status"),
      "remandPeriodDays" to listOf("remandPeriodDays"),
    )

    // Design proposal §6. M1: ETD/LTD offset at exactly 18 months. M2: remand longer than the sentence.
    private val EXPECTED_MISMATCHES: Map<Pair<String, String>, String> = mapOf(
      ("I" to "etd") to "M1",
      ("I" to "etd.status") to "M1",
      ("I" to "ltd") to "M1",
      ("I" to "ltd.status") to "M1",
      ("I" to "erd") to "M1",
      ("I" to "erd.status") to "M1",
      ("G" to "effective.sled") to "M2",
    )
  }
}
