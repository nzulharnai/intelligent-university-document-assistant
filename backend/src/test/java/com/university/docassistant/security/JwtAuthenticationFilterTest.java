package com.university.docassistant.security;

import com.university.docassistant.entity.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who the filter lets in: a valid token of an existing user with the same role and the same password as when the
 * token was issued. Anything else continues unauthenticated (401 downstream).
 */
class JwtAuthenticationFilterTest {

    private static final String SECRET = "dGVzdC1vbmx5LWp3dC1zZWNyZXQtZm9yLWZpbHRlci10ZXN0cy0xMjM0NTY3ODk=";
    private static final String OTHER_SECRET = "YW5vdGhlci10ZXN0LW9ubHktand0LXNlY3JldC1mb3ItZmlsdGVyLXRlc3RzLTk=";
    private static final String EMAIL = "student@uni.kz";
    private static final String OLD_HASH = "$2a$10$oldoldoldoldoldoldoldoOldHashOfThePasswordBeforeReset1";
    private static final String NEW_HASH = "$2a$10$newnewnewnewnewnewnewnNewHashOfThePasswordAfterReset11";

    private final JwtTokenProvider jwt = new JwtTokenProvider(SECRET, 3_600_000);
    private final Map<String, UserDetails> users = new HashMap<>();
    private final UserDetailsService userDetailsService = email -> {
        UserDetails user = users.get(email);
        if (user == null) {
            throw new UsernameNotFoundException(email);
        }
        return user;
    };
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, userDetailsService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aValidTokenAuthenticatesTheUserWithTheirRole() throws Exception {
        saveUser(EMAIL, OLD_HASH, Role.ROLE_STUDENT);

        Authentication authentication = filterWith(jwt.generateToken(EMAIL, Role.ROLE_STUDENT, OLD_HASH));

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo(EMAIL);
        assertThat(authentication.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_STUDENT");
    }

    @Test
    void aTokenIssuedBeforeAPasswordResetIsRejected() throws Exception {
        String tokenOfTheOldPassword = jwt.generateToken(EMAIL, Role.ROLE_STUDENT, OLD_HASH);
        saveUser(EMAIL, NEW_HASH, Role.ROLE_STUDENT);                        // the password was reset

        assertThat(filterWith(tokenOfTheOldPassword)).isNull();
    }

    @Test
    void aTokenIssuedAfterThePasswordResetWorks() throws Exception {
        saveUser(EMAIL, NEW_HASH, Role.ROLE_STUDENT);

        assertThat(filterWith(jwt.generateToken(EMAIL, Role.ROLE_STUDENT, NEW_HASH))).isNotNull();
    }

    @Test
    void aGoogleAccountWithoutAPasswordIsAuthenticated() throws Exception {
        saveUser("google@gmail.com", "", Role.ROLE_STUDENT);                 // CustomUserDetailsService gives ""

        assertThat(filterWith(jwt.generateToken("google@gmail.com", Role.ROLE_STUDENT, null))).isNotNull();
    }

    @Test
    void aTokenWithoutAPasswordStampIsStillAccepted() throws Exception {
        saveUser(EMAIL, OLD_HASH, Role.ROLE_STUDENT);

        assertThat(filterWith(jwt.generateToken(EMAIL, Role.ROLE_STUDENT))).isNotNull();
    }

    @Test
    void aTokenWhoseRoleChangedSinceIsRejected() throws Exception {
        String studentToken = jwt.generateToken(EMAIL, Role.ROLE_STUDENT, OLD_HASH);
        saveUser(EMAIL, OLD_HASH, Role.ROLE_TEACHER);

        assertThat(filterWith(studentToken)).isNull();
    }

    @Test
    void aTokenOfADeletedUserIsRejected() throws Exception {
        assertThat(filterWith(jwt.generateToken("deleted@uni.kz", Role.ROLE_STUDENT, OLD_HASH))).isNull();
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRejected() throws Exception {
        saveUser(EMAIL, OLD_HASH, Role.ROLE_ADMIN);
        String forged = new JwtTokenProvider(OTHER_SECRET, 3_600_000).generateToken(EMAIL, Role.ROLE_ADMIN, OLD_HASH);

        assertThat(filterWith(forged)).isNull();
    }

    @Test
    void anExpiredTokenIsRejected() throws Exception {
        saveUser(EMAIL, OLD_HASH, Role.ROLE_STUDENT);
        String expired = new JwtTokenProvider(SECRET, -1_000).generateToken(EMAIL, Role.ROLE_STUDENT, OLD_HASH);

        assertThat(filterWith(expired)).isNull();
    }

    @Test
    void garbageAndMissingHeadersAreIgnored() throws Exception {
        assertThat(filterWith("not-a-jwt")).isNull();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void thePasswordStampIsStableAndDependsOnTheKey() {
        assertThat(jwt.passwordStamp(OLD_HASH)).isEqualTo(jwt.passwordStamp(OLD_HASH))
                .isNotEqualTo(jwt.passwordStamp(NEW_HASH))
                .isNotEqualTo(new JwtTokenProvider(OTHER_SECRET, 1).passwordStamp(OLD_HASH))
                .doesNotContain(OLD_HASH);
    }

    private void saveUser(String email, String hash, Role role) {
        users.put(email, User.withUsername(email).password(hash).authorities(role.name()).build());
    }

    private Authentication filterWith(String token) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).as("the request always continues down the chain").isNotNull();
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
