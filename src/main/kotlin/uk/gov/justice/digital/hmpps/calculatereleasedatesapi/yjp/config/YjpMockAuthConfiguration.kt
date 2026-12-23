package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.web.SecurityFilterChain

/**
 * LOCAL DEVELOPMENT ONLY. Turns off authentication for paths under /yjp so a local UI can call the API with no token.
 *
 * Loaded only when the "yjp-mock-auth" profile is active. Never activate it in a deployed environment.
 *
 * Requests under /yjp are handled by this chain, not the main one in ResourceServerConfiguration.
 * They run as an anonymous user that has the YJP role, so @PreAuthorize on the controller passes.
 * Any Authorization header is ignored: this chain has no JWT decoder. All other paths still need a token.
 */
@Configuration
@Profile("yjp-mock-auth")
class YjpMockAuthConfiguration {
  @Bean
  @Order(Ordered.HIGHEST_PRECEDENCE)
  fun yjpMockAuthFilterChain(http: HttpSecurity): SecurityFilterChain {
    http {
      securityMatcher("/yjp/**")
      sessionManagement {
        sessionCreationPolicy = SessionCreationPolicy.STATELESS
      }
      csrf { disable() }
      anonymous {
        principal = "yjp-local-mock-user"
        authorities = listOf(SimpleGrantedAuthority("ROLE_CALCULATE_RELEASE_DATES__YOUTH_DTO__RW"))
      }
      authorizeHttpRequests {
        authorize(anyRequest, permitAll)
      }
    }
    return http.build()
  }
}
