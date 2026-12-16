package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.treeToValue
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.CalculatedTerm
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
import java.time.LocalDate
import java.util.stream.Stream

data class YjpTestScenario(
  val name: String,
  val filename: String,
  val input: YjpInput,
  val expected: YjpOutput,
) {
  override fun toString(): String = name
}

object YjpJsonTestLoader {
  private val mapper = jacksonObjectMapper()
    .registerModule(JavaTimeModule())
    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

  @JvmStatic
  fun loadScenarios(): Stream<YjpTestScenario> {
    val stream = YjpJsonTestLoader::class.java.getResourceAsStream("/yjp-test-cases.json")
      ?: error("Could not find /yjp/yjp-test-cases.json on test classpath")

    val rootArray = mapper.readTree(stream)

    return rootArray.mapIndexed { index, caseNode ->
      val name = caseNode["name"].asText()
      val input: YjpInput = mapper.treeToValue(caseNode["input"])
      val outputNode = caseNode["output"]

      val expected = YjpOutput(
        calculatedTerms = listOf(
          CalculatedTerm(
            inputSentence = null,
            totalDaysInTerm = null,
            totalDaysMTD = null,
            sled = outputNode.path("effectiveDates").path("sled").path("data").asLocalDate(),
            mtd = outputNode.path("effectiveDates").path("mtd").path("data").asLocalDate(),
          ),
        ),
        ltd = outputNode.path("ltd").path("data").asLocalDate(),
        etd = outputNode.path("etd").path("data").asLocalDate(),
      )

      YjpTestScenario(
        name = name,
        filename = "${"%02d".format(index + 1)}-${name.toSlug()}",
        input = input,
        expected = expected,
      )
    }.stream()
  }

  private fun JsonNode?.asLocalDate(): LocalDate? = if (this != null && isTextual) LocalDate.parse(asText()) else null

  private fun String.toSlug(): String = lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
}
