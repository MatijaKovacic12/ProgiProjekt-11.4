package touristAgency.unitTests.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import touristAgency.config.OAuth2LoginSuccessHandler;
import touristAgency.config.SecurityConfig;
import touristAgency.controllers.TripController;
import touristAgency.models.AppUser;
import touristAgency.models.Role;
import touristAgency.services.AuthService;
import touristAgency.services.CurrentUserService;
import touristAgency.services.TripService;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TripController.class)
@Import({SecurityConfig.class, OAuth2LoginSuccessHandler.class, CurrentUserService.class})
@TestPropertySource(properties = "app.frontend-url=http://localhost:5173")
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TripService tripService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private ClientRegistrationRepository clientRegistrationRepository;

    @ParameterizedTest
    @CsvSource({
            "POST, /api/trips",
            "PUT, /api/trips/1",
            "DELETE, /api/trips/1",
            "POST, /api/trips/1/sessions",
            "DELETE, /api/trips/1/sessions/2"
    })
    void tripChanges_returnUnauthorizedWithoutLogin(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tripService);
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/trips",
            "PUT, /api/trips/1",
            "DELETE, /api/trips/1",
            "POST, /api/trips/1/sessions",
            "DELETE, /api/trips/1/sessions/2"
    })
    void tripChanges_returnForbiddenForRegularUser(String method, String path) throws Exception {
        loggedInAs(Role.USER);

        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(oidcLogin())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(tripService);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void deleteTrip_returnsForbiddenForEveryRoleExceptAdmin(Role role) throws Exception {
        loggedInAs(role);

        mockMvc.perform(delete("/api/trips/1").with(oidcLogin()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(tripService);
    }

    @Test
    void tripChanges_areAllowedForAdmin() throws Exception {
        loggedInAs(Role.ADMIN);

        mockMvc.perform(delete("/api/trips/1").with(oidcLogin())).andExpect(status().isOk());
        mockMvc.perform(delete("/api/trips/1/sessions/2").with(oidcLogin())).andExpect(status().isOk());

        verify(tripService).deleteTrip(1L);
        verify(tripService).cancelSession(1L, 2L);
    }

    @ParameterizedTest
    @CsvSource({"/api/trips", "/api/trips/1", "/api/trips/1/sessions"})
    void tripBrowsing_isPublic(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk());
    }

    @Test
    void failedLogin_redirectsToFrontendLoginWithError() throws Exception {
        mockMvc.perform(get("/login/oauth2/code/google")
                        .param("error", "access_denied").param("state", "state"))
                .andExpect(redirectedUrl("http://localhost:5173/login?error=true"));
    }

    private void loggedInAs(Role role) {
        AppUser user = new AppUser();
        user.setRole(role);
        when(authService.findUser(any(), any())).thenReturn(Optional.of(user));
    }
}
