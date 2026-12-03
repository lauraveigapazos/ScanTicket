package es.udc.tfg.scanticket.rest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import es.udc.tfg.scanticket.rest.common.JwtFilter;
import es.udc.tfg.scanticket.rest.common.JwtGeneratorImpl;
import es.udc.tfg.scanticket.rest.common.JwtInfo;

/**
 * Unit tests for JwtFilter with a real JwtGeneratorImpl. No Spring context needed.
 */
public class JwtFilterTest {

    private static final String SIGN_KEY = "test-only-key-test-only-key-test-only-key-test-only-key-0123456789";

    private JwtGeneratorImpl jwtGenerator;
    private JwtFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    private JwtGeneratorImpl generator(String signKey, long expirationMinutes) {
        JwtGeneratorImpl generator = new JwtGeneratorImpl();
        ReflectionTestUtils.setField(generator, "signKey", signKey);
        ReflectionTestUtils.setField(generator, "expirationMinutes", expirationMinutes);
        return generator;
    }

    @Before
    public void setUp() {
        jwtGenerator = generator(SIGN_KEY, 60);
        filter = new JwtFilter();
        ReflectionTestUtils.setField(filter, "jwtGenerator", jwtGenerator);
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @After
    public void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testValidToken_SetsAttributesAndAuthentication() throws Exception {

        String token = jwtGenerator.generate(new JwtInfo(5L, "user", "USER"));
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, response, chain);

        assertEquals(5L, request.getAttribute("userId"));
        assertEquals(token, request.getAttribute("serviceToken"));
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("user", auth.getName());
        assertEquals("ROLE_USER", auth.getAuthorities().iterator().next().getAuthority());
        assertEquals(request, chain.getRequest());

    }

    @Test
    public void testNoHeader_PassesThroughUnauthenticated() throws Exception {

        filter.doFilter(request, response, chain);

        assertNull(request.getAttribute("userId"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(request, chain.getRequest());

    }

    @Test
    public void testNonBearerHeader_PassesThroughUnauthenticated() throws Exception {

        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        assertNull(request.getAttribute("userId"));
        assertEquals(request, chain.getRequest());

    }

    @Test
    public void testMalformedToken_Returns401AndStopsChain() throws Exception {

        request.addHeader("Authorization", "Bearer not.a.jwt");

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());

    }

    @Test
    public void testTokenSignedWithOtherKey_Returns401() throws Exception {

        String forged = generator(SIGN_KEY.replace('0', 'X'), 60).generate(new JwtInfo(5L, "user", "ADMIN"));
        request.addHeader("Authorization", "Bearer " + forged);

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

    }

    @Test
    public void testExpiredToken_Returns401() throws Exception {

        String expired = generator(SIGN_KEY, -1).generate(new JwtInfo(5L, "user", "USER"));
        request.addHeader("Authorization", "Bearer " + expired);

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());

    }

}
