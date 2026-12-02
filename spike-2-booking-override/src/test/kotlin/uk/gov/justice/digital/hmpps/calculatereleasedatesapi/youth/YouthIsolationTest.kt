package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.RestControllerAdvice
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.validation.validator.Validator
import uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth.controller.YouthDtoCalculationController
import java.io.File
import java.nio.file.Paths

/**
 * Guards the separation between CRDS code and youth code. Plain file and class scanning, no extra dependency.
 */
class YouthIsolationTest {

  private val mainRoot = File("src/main/kotlin/uk/gov/justice/digital/hmpps/calculatereleasedatesapi")
  private val youthRoot = File(mainRoot, "youth")

  @Test
  fun `no CRDS file outside youth imports from the youth package`() {
    assertThat(youthRoot).isDirectory()
    val offenders = mainRoot.walkTopDown()
      .filter { it.isFile && it.extension == "kt" }
      .filterNot { it.toPath().startsWith(youthRoot.toPath()) }
      .filter { file -> file.readLines().any { it.trim().startsWith("import $YOUTH_PACKAGE.") || it.contains("$YOUTH_PACKAGE.") } }
      .map { it.path }
      .toList()

    assertThat(offenders).describedAs("CRDS files that reference the youth package").isEmpty()
  }

  @Test
  fun `no youth source file references the CRDS Validator interfaces`() {
    val offenders = youthSources()
      .filter { file -> file.readLines().any { it.contains("calculatereleasedatesapi.validation.validator.") || VALIDATOR_SUPERTYPE.containsMatchIn(it) } }
      .map { it.path }

    assertThat(offenders).describedAs("youth files that import or extend a CRDS Validator").isEmpty()
  }

  @Test
  fun `no youth class implements Validator or is controller advice`() {
    val classes = youthClasses()
    assertThat(classes).describedAs("compiled youth classes").isNotEmpty()

    assertThat(classes.filter { Validator::class.java.isAssignableFrom(it) }.map { it.name })
      .describedAs("youth classes implementing the CRDS Validator interface")
      .isEmpty()
    assertThat(
      classes.filter { it.isAnnotationPresent(RestControllerAdvice::class.java) || it.isAnnotationPresent(ControllerAdvice::class.java) }.map { it.name },
    ).describedAs("youth classes annotated as global controller advice").isEmpty()
  }

  private fun youthSources(): List<File> = youthRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

  private fun youthClasses(): List<Class<*>> {
    val classesRoot = Paths.get(YouthDtoCalculationController::class.java.protectionDomain.codeSource.location.toURI()).toFile()
    val youthDir = File(classesRoot, YOUTH_PACKAGE.replace('.', '/'))
    return youthDir.walkTopDown()
      .filter { it.isFile && it.extension == "class" }
      .map { it.relativeTo(classesRoot).path.removeSuffix(".class").replace(File.separatorChar, '.') }
      .map { Class.forName(it, false, javaClass.classLoader) }
      .toList()
  }

  companion object {
    private const val YOUTH_PACKAGE = "uk.gov.justice.digital.hmpps.calculatereleasedatesapi.youth"
    private val VALIDATOR_SUPERTYPE = Regex("""\bclass\s+\w+.*:\s*.*\b(Validator|PreCalculationSourceDataValidator|PreCalculationBookingValidator|PostCalculationValidator|SentenceValidator)\b""")
  }
}
