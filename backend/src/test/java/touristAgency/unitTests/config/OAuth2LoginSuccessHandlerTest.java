package touristAgency.unitTests.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import touristAgency.config.OAuth2LoginSuccessHandler;
import touristAgency.models.AppUser;
import touristAgency.models.Role;
import touristAgency.services.AuthService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class OAuth2LoginSuccessHandlerTest {
    private final AuthService authService = mock(AuthService.class);
    private final OAuth2LoginSuccessHandler handler = new OAuth2LoginSuccessHandler(authService, "http://localhost:5173");

    @ParameterizedTest
    @CsvSource({
            "USER, /tours",
            "ADMIN, /admin",
            "ORGANIZER, /organizer",
            "GUIDE, /guide-dashboard",
            "MANAGER, /agency-manager"
    })
    void onAuthenticationSuccess_redirectsToHomePageForRole(Role role, String path) throws Exception {
        when(authService.loginOrRegister("google", "sub-1", "ana@test.hr", "Ana", "Horvat", true))
                .thenReturn(userWithRole(role));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin());

        assertEquals("http://localhost:5173" + path, response.getRedirectedUrl());
    }

    @Test
    void onAuthenticationSuccess_savesUserAndRedirectsToFrontend() throws Exception {
        when(authService.loginOrRegister("google", "sub-1", "ana@test.hr", "Ana", "Horvat", true))
                .thenReturn(userWithRole(Role.USER));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin());

        verify(authService).loginOrRegister("google", "sub-1", "ana@test.hr", "Ana", "Horvat", true);
        assertEquals("http://localhost:5173/tours", response.getRedirectedUrl());
    }

    @Test
    void onAuthenticationSuccess_redirectsToLoginWithErrorWhenLoginFails() throws Exception {
        when(authService.loginOrRegister("google", "sub-1", "ana@test.hr", "Ana", "Horvat", true))
                .thenThrow(new IllegalStateException("Email is not verified by provider"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin());

        assertEquals("http://localhost:5173/login?error=true", response.getRedirectedUrl());
    }

    @Test
    void onAuthenticationSuccess_microsoftLoginSplitsFullNameAndUsesXmsEdov() throws Exception {
        when(authService.loginOrRegister("microsoft", "ms-1", "ana@fer.hr", "Ana", "Marija Horvat", true))
                .thenReturn(userWithRole(Role.USER));
        MockHttpServletResponse response = new MockHttpServletResponse();
        OidcIdToken idToken = OidcIdToken.withTokenValue("token")
                .subject("ms-1")
                .claim("email", "ana@fer.hr")
                .claim("xms_edov", true)
                .claim("name", "Ana Marija Horvat")
                .build();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, login(idToken, "microsoft"));

        verify(authService).loginOrRegister("microsoft", "ms-1", "ana@fer.hr", "Ana", "Marija Horvat", true);
        assertEquals("http://localhost:5173/tours", response.getRedirectedUrl());
    }

    @Test
    void onAuthenticationSuccess_microsoftLoginWithoutEmailUsesPreferredUsername() throws Exception {
        when(authService.loginOrRegister("microsoft", "ms-1", "ana@fer.hr", "Ana", null, false))
                .thenReturn(userWithRole(Role.USER));
        OidcIdToken idToken = OidcIdToken.withTokenValue("token")
                .subject("ms-1")
                .claim("preferred_username", "ana@fer.hr")
                .claim("name", "Ana")
                .build();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), new MockHttpServletResponse(), login(idToken, "microsoft"));

        verify(authService).loginOrRegister("microsoft", "ms-1", "ana@fer.hr", "Ana", null, false);
    }

    @Test
    void onAuthenticationSuccess_redirectsToLoginWithErrorWhenNoEmail() throws Exception {
        OidcIdToken idToken = OidcIdToken.withTokenValue("token")
                .subject("ms-1")
                .claim("name", "Ana Horvat")
                .build();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, login(idToken, "microsoft"));

        verifyNoInteractions(authService);
        assertEquals("http://localhost:5173/login?error=true", response.getRedirectedUrl());
    }

    private AppUser userWithRole(Role role) {
        AppUser user = new AppUser();
        user.setRole(role);
        return user;
    }

    private OAuth2AuthenticationToken login(OidcIdToken idToken, String provider) {
        OidcUser user = new DefaultOidcUser(List.of(), idToken);
        return new OAuth2AuthenticationToken(user, List.of(), provider);
    }

    private OAuth2AuthenticationToken googleLogin() {
        OidcIdToken idToken = OidcIdToken.withTokenValue("token")
                .subject("sub-1")
                .claim("email", "ana@test.hr")
                .claim("email_verified", true)
                .claim("given_name", "Ana")
                .claim("family_name", "Horvat")
                .build();
        return login(idToken, "google");
    }
}
