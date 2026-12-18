package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.controller

import com.fasterxml.jackson.core.json.JsonReadFeature
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.kotlinModule
import com.fasterxml.jackson.module.kotlin.treeToValue
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpInput
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.model.external.YjpOutput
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
  // The YJP API marks "no TUSED" with the epoch date
  private const val YJP_NO_DATE = "1970-01-01"

  private val mapper = JsonMapper.builder()
    .addModule(kotlinModule())
    .addModule(JavaTimeModule())
    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    // the test cases file carries // notes on some lines
    .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS)
    .build()

  @JvmStatic
  fun loadScenarios(): Stream<YjpTestScenario> {
    val stream = YjpJsonTestLoader::class.java.getResourceAsStream("/yjp-test-cases.json")
      ?: error("Could not find /yjp-test-cases.json on test classpath")

    val rootArray = mapper.readTree(stream)

    return rootArray.mapIndexed { index, caseNode ->
      val name = caseNode["name"].asText()
      val input: YjpInput = mapper.treeToValue(caseNode["input"])
      val expected: YjpOutput = mapper.treeToValue(toYjpOutputShape(caseNode["output"]))

      YjpTestScenario(
        name = name,
        filename = "${"%02d".format(index + 1)}-${name.toSlug()}",
        input = input,
        expected = expected,
      )
    }.stream()
  }

  /*
   * The YJP API wraps each date as { "data": date, "metadata": {...} }, uses data: 0 for "not calculated"
   * and names TUSED in capitals. YjpOutput holds plain dates, so unwrap them: a non-date data becomes null.
   */
  private fun toYjpOutputShape(node: JsonNode): JsonNode = when {
    node.isObject && node.has("data") -> {
      val data = node["data"]
      if (data.isTextual) data else JsonNodeFactory.instance.nullNode()
    }
    node.isObject -> {
      val result = ObjectNode(JsonNodeFactory.instance)
      node.properties().forEach { (key, value) ->
        if (key == "TUSED") {
          result.set<JsonNode>("tused", if (value.asText() == YJP_NO_DATE) JsonNodeFactory.instance.nullNode() else value)
        } else {
          result.set<JsonNode>(key, toYjpOutputShape(value))
        }
      }
      result
    }
    node.isArray -> JsonNodeFactory.instance.arrayNode().apply { node.forEach { add(toYjpOutputShape(it)) } }
    else -> node
  }

  private fun String.toSlug(): String = lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
}
