package com.creactiva.iatutoreduadmin.support;

import com.creactiva.iatutoreduadmin.identity.adapter.out.persistence.IdentityAuthenticatedUserLookup;
import com.creactiva.iatutoreduadmin.shared.security.AuthenticatedUserLookup;
import com.jayway.jsonpath.JsonPath;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Optional;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Soporte de pruebas para JWT de Auth0 con MockMvc ({@code jwt()}: no se firma ni decodifica ningun token).
 * <ul>
 *   <li>{@link #user(int, String)}: token de un usuario con id local conocido. Su {@code sub} usa el prefijo
 *       {@value #SUBJECT_PREFIX}, que {@link LookupConfiguration} resuelve directamente al id (sustituye al
 *       antiguo {@code sub} numerico del JWT local). Cualquier otro {@code sub} se resuelve con la busqueda
 *       real por {@code auth0_sub}.</li>
 *   <li>{@link #syncStudent(MockMvc, String)}: registra un estudiante real con {@code POST /api/v1/users/me/sync}
 *       (sustituye al antiguo {@code POST /api/v1/auth/register}).</li>
 * </ul>
 */
public final class TestJwt {
    public static final String SUBJECT_PREFIX = "test-user|";
    public static final String ROLES_CLAIM = "https://api.iatutoredu.com/roles";

    private TestJwt() { }

    public static RequestPostProcessor user(int userId, String role) {
        return jwt().jwt(token -> token.subject(SUBJECT_PREFIX + userId).claim(ROLES_CLAIM, java.util.List.of(role)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /** Token de Auth0 de un estudiante con correo verificado. */
    public static RequestPostProcessor auth0Student(String subject, String email) {
        return jwt().jwt(token -> token.subject(subject)
                        .claim("email", email)
                        .claim("email_verified", true)
                        .claim("name", "Alumno Prueba")
                        .claim(ROLES_CLAIM, java.util.List.of("ESTUDIANTE")))
                .authorities(new SimpleGrantedAuthority("ROLE_ESTUDIANTE"));
    }

    /** Crea un estudiante via sincronizacion y devuelve su id de USUARIO. */
    public static int syncStudent(MockMvc mvc, String email) throws Exception {
        String body = mvc.perform(post("/api/v1/users/me/sync")
                        .with(auth0Student("auth0|" + UUID.randomUUID(), email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.userId");
    }

    @TestConfiguration
    public static class LookupConfiguration {
        @Bean
        @Primary
        AuthenticatedUserLookup testAuthenticatedUserLookup(IdentityAuthenticatedUserLookup real) {
            return subject -> subject.startsWith(SUBJECT_PREFIX)
                    ? Optional.of(Integer.valueOf(subject.substring(SUBJECT_PREFIX.length())))
                    : real.findUserIdBySubject(subject);
        }
    }
}
