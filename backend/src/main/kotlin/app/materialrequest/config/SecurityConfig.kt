package app.materialrequest.config

import app.materialrequest.domain.ApiErrors
import app.materialrequest.web.ProblemWriter
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
import org.springframework.web.client.RestTemplate
import java.time.Duration

/** EntraID の資格（JWT）の検証。署名、発行者、宛先、有効期限（時計のずれ 60 秒まで）（SD1）。 */
object JwtSupport {
    fun validator(auth: AppProperties.Auth): OAuth2TokenValidator<Jwt> =
        DelegatingOAuth2TokenValidator(
            JwtTimestampValidator(Duration.ofSeconds(auth.clockSkewSeconds)),
            JwtIssuerValidator(auth.issuer),
            OAuth2TokenValidator { jwt ->
                if (jwt.audience?.contains(auth.audience) == true) {
                    OAuth2TokenValidatorResult.success()
                } else {
                    OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_token", "宛先が違います", null))
                }
            },
        )
}

@Configuration
@ConditionalOnWebApplication
class JwtConfig {
    /** 署名の鍵の取得にも、時間切れ 3 秒を置く（RL5、RL9）。 */
    @Bean
    @ConditionalOnExpression("!'\${app.auth.jwk-set-uri:}'.isEmpty()")
    fun jwtDecoder(properties: AppProperties): JwtDecoder {
        val factory =
            SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(Duration.ofSeconds(3))
                setReadTimeout(Duration.ofSeconds(3))
            }
        val decoder =
            NimbusJwtDecoder.withJwkSetUri(properties.auth.jwkSetUri).restOperations(RestTemplate(factory)).build()
        decoder.setJwtValidator(JwtSupport.validator(properties.auth))
        return decoder
    }
}

@Configuration
@ConditionalOnWebApplication
class SecurityConfig {
    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        properties: AppProperties,
        problems: ProblemWriter,
    ): SecurityFilterChain {
        val converter =
            JwtAuthenticationConverter().apply {
                setJwtGrantedAuthoritiesConverter(
                    JwtGrantedAuthoritiesConverter().apply {
                        setAuthoritiesClaimName("roles")
                        setAuthorityPrefix("ROLE_")
                    },
                )
            }
        http
            .csrf { it.disable() } // 資格は Authorization ヘッダーで送り、Cookie に置かないので、CSRF の対象にならない。[SD7]
            .cors { it.disable() } // 同じドメインで配信するため、CORS は置かない。
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it.requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/health").permitAll()
                it.requestMatchers("/internal/**").hasAuthority("ROLE_${properties.auth.internalRole}")
                it.requestMatchers("/v1/**").authenticated()
                it.anyRequest().denyAll()
            }.oauth2ResourceServer { rs ->
                rs.jwt { jwt -> jwt.jwtAuthenticationConverter(converter) }
                rs.authenticationEntryPoint { _, response, _ -> problems.write(response, ApiErrors.unauthenticated()) }
                rs.accessDeniedHandler { _, response, _ -> problems.write(response, ApiErrors.forbidden()) }
            }.exceptionHandling {
                it.authenticationEntryPoint { _, response, _ -> problems.write(response, ApiErrors.unauthenticated()) }
                it.accessDeniedHandler { _, response, _ -> problems.write(response, ApiErrors.forbidden()) }
            }.headers { headers ->
                headers.contentSecurityPolicy { it.policyDirectives("default-src 'none'; frame-ancestors 'none'") }
                headers.httpStrictTransportSecurity { it.includeSubDomains(true).maxAgeInSeconds(31_536_000) }
                headers.referrerPolicy { it.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER) }
                headers.frameOptions { it.deny() }
            }.formLogin(AbstractHttpConfigurer<*, *>::disable)
            .httpBasic(AbstractHttpConfigurer<*, *>::disable)
            .logout(AbstractHttpConfigurer<*, *>::disable)
        return http.build()
    }
}
