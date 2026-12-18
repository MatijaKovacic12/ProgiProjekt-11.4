package touristAgency.unitTests.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import touristAgency.controllers.TripController;
import touristAgency.dto.CreateTripRequest;
import touristAgency.dto.PriceCalculationResponse;
import touristAgency.dto.TripDetailsResponse;
import touristAgency.dto.TripSearchCriteria;
import touristAgency.dto.UpdateTripRequest;
import touristAgency.dto.TripSummaryResponse;
import touristAgency.exceptions.ResourceNotFoundException;
import touristAgency.services.TripService;
import touristAgency.controllers.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import touristAgency.dto.CancelPreviewResponse;
import touristAgency.exceptions.ForbiddenException;
import touristAgency.exceptions.UnauthorizedException;
import touristAgency.models.AppUser;
import touristAgency.models.Role;
import touristAgency.services.CurrentUserService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@ExtendWith(MockitoExtension.class)
class TripControllerTest {

    private MockMvc mockMvc;

    @Mock
    private TripService tripService;

    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private TripController tripController;

    private final OAuth2AuthenticationToken token = mock(OAuth2AuthenticationToken.class);
    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders.standaloneSetup(tripController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/trips vraća status 200 OK i JSON listu")
    void getAllTrips_returns200AndJsonArray() throws Exception {
        TripSummaryResponse trip = TripSummaryResponse.builder()
                .id(1L)
                .title("Zagreb Tour")
                .price(new BigDecimal("25.00"))
                .build();

        when(tripService.getAllTrips()).thenReturn(List.of(trip));

        mockMvc.perform(get("/api/trips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].title").value("Zagreb Tour"));
    }

    @Test
    @DisplayName("GET /api/trips/paged vraća 200 OK i traženu stranicu izleta")
    void getTripsPage_returns200AndPage() throws Exception {
        TripSummaryResponse trip = TripSummaryResponse.builder()
                .id(1L)
                .title("Zagreb Tour")
                .price(new BigDecimal("25.00"))
                .build();
        Pageable pageable = PageRequest.of(1, 15);

        when(tripService.searchTripsPage(any(TripSearchCriteria.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(trip), pageable, 16));

        mockMvc.perform(get("/api/trips/paged").param("page", "1").param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Zagreb Tour"))
                .andExpect(jsonPath("$.totalElements").value(16))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @DisplayName("GET /api/trips/paged prima iste kriterije kao /api/trips i prosljeđuje ih zajedno s paginacijom")
    void getTripsPage_withCriteria_passesCriteriaAndPageable() throws Exception {
        Pageable pageable = PageRequest.of(1, 15);
        when(tripService.searchTripsPage(any(TripSearchCriteria.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        mockMvc.perform(get("/api/trips/paged")
                        .param("page", "1").param("size", "15")
                        .param("search", "grad").param("location", "Zagreb")
                        .param("categoryId", "5")
                        .param("dateFrom", "2026-12-20T00:00:00.000Z")
                        .param("dateTo", "2026-12-28T00:00:00.000Z")
                        .param("minDuration", "60").param("maxDuration", "240")
                        .param("minPrice", "10").param("maxPrice", "50")
                        .param("requiredSeats", "4"))
                .andExpect(status().isOk());

        ArgumentCaptor<TripSearchCriteria> captor = ArgumentCaptor.forClass(TripSearchCriteria.class);
        verify(tripService).searchTripsPage(captor.capture(), eq(pageable));
        TripSearchCriteria c = captor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("grad", c.getSearch());
        org.junit.jupiter.api.Assertions.assertEquals("Zagreb", c.getLocation());
        org.junit.jupiter.api.Assertions.assertEquals(5L, c.getCategoryId());
        org.junit.jupiter.api.Assertions.assertEquals(java.time.OffsetDateTime.parse("2026-12-20T00:00:00Z"), c.getDateFrom());
        org.junit.jupiter.api.Assertions.assertEquals(java.time.OffsetDateTime.parse("2026-12-28T00:00:00Z"), c.getDateTo());
        org.junit.jupiter.api.Assertions.assertEquals(60, c.getMinDuration());
        org.junit.jupiter.api.Assertions.assertEquals(240, c.getMaxDuration());
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("10"), c.getMinPrice());
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("50"), c.getMaxPrice());
        org.junit.jupiter.api.Assertions.assertEquals(4, c.getRequiredSeats());
    }

    @Test
    @DisplayName("GET /api/trips/paged s nevaljanim rasponom kriterija vraća 400 (iz servisa)")
    void getTripsPage_invalidCriteria_returns400() throws Exception {
        when(tripService.searchTripsPage(any(TripSearchCriteria.class), any(Pageable.class)))
                .thenThrow(new touristAgency.exceptions.BadRequestException("minPrice must not be greater than maxPrice"));

        mockMvc.perform(get("/api/trips/paged").param("minPrice", "60").param("maxPrice", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("minPrice must not be greater than maxPrice"));
    }

    @Test
    @DisplayName("GET /api/trips/paged s prevelikom veličinom stranice vraća 400")
    void getTripsPage_tooLargeSize_returns400() throws Exception {
        mockMvc.perform(get("/api/trips/paged").param("size", "101"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("GET /api/trips samo s brojem osoba koristi pretragu, a ne popis svih izleta")
    void getAllTrips_withOnlyRequiredSeats_usesSearch() throws Exception {
        when(tripService.searchTrips(any(TripSearchCriteria.class))).thenReturn(List.of());

        mockMvc.perform(get("/api/trips").param("requiredSeats", "1"))
                .andExpect(status().isOk());

        verify(tripService).searchTrips(any(TripSearchCriteria.class));
        verify(tripService, never()).getAllTrips();
    }

    @Test
    @DisplayName("GET /api/trips/paged s negativnom stranicom vraća 400")
    void getTripsPage_negativePage_returns400() throws Exception {
        mockMvc.perform(get("/api/trips/paged").param("page", "-1"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("GET /api/trips/{id} vraća 200 OK kada izlet postoji")
    void getTripById_whenFound_returns200() throws Exception {
        TripDetailsResponse details = TripDetailsResponse.builder()
                .id(100L)
                .title("Zagreb Walking Tour")
                .price(new BigDecimal("25.00"))
                .build();

        when(tripService.getTripById(100L)).thenReturn(details);

        mockMvc.perform(get("/api/trips/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100L))
                .andExpect(jsonPath("$.title").value("Zagreb Walking Tour"));
    }

    @Test
    @DisplayName("GET /api/trips/{id} vraća 404 Not Found kada izlet ne postoji")
    void getTripById_whenNotFound_returns404() throws Exception {
        when(tripService.getTripById(999L))
                .thenThrow(new ResourceNotFoundException("Trip with id 999 not found"));

        mockMvc.perform(get("/api/trips/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Trip with id 999 not found"));
    }

    @Test
    @DisplayName("POST /api/trips vraća 201 Created sa Location zaglavljem")
    void createTrip_whenValid_returns201AndLocationHeader() throws Exception {
        // Čisti JSON tekstualni blok - bez potrebe za ObjectMapperom
        String jsonPayload = """
            {
                "title": "Dubrovnik Tour",
                "description": "Historic tour",
                "categoryId": 1,
                "durationMinutes": 120,
                "price": 30.00,
                "maxParticipants": 15
            }
            """;

        TripDetailsResponse createdResponse = TripDetailsResponse.builder()
                .id(50L)
                .title("Dubrovnik Tour")
                .build();

        when(tripService.createTrip(any(CreateTripRequest.class))).thenReturn(createdResponse);

        mockMvc.perform(post("/api/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/trips/50"))
                .andExpect(jsonPath("$.id").value(50L));
    }

    @Test
    @DisplayName("POST /api/trips sa znamenitostima vraća 201 i prosljeđuje znamenitosti servisu")
    void createTrip_withLandmarks_returns201AndPassesLandmarks() throws Exception {
        String json = """
            {
                "title": "Dubrovnik Tour", "description": "Historic tour", "categoryId": 1,
                "durationMinutes": 120, "price": 30.00, "maxParticipants": 15,
                "location": "Dubrovnik", "departurePoint": "Pile Gate",
                "latitude": 42.6412, "longitude": 18.1105,
                "landmarks": [
                    {"name": "Stradun", "description": "Glavna ulica", "significance": "Središte", "latitude": 42.641, "longitude": 18.11},
                    {"name": "Onofrio", "description": "Fontana", "latitude": 42.6413, "longitude": 18.1103}
                ]
            }
            """;
        when(tripService.createTrip(any(CreateTripRequest.class)))
                .thenReturn(TripDetailsResponse.builder().id(50L).title("Dubrovnik Tour").build());

        mockMvc.perform(post("/api/trips").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());

        ArgumentCaptor<CreateTripRequest> captor = ArgumentCaptor.forClass(CreateTripRequest.class);
        verify(tripService).createTrip(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(2, captor.getValue().getLandmarks().size());
        org.junit.jupiter.api.Assertions.assertEquals("Stradun", captor.getValue().getLandmarks().get(0).getName());
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("42.6412"), captor.getValue().getLatitude());
    }

    @Test
    @DisplayName("POST /api/trips odbija znamenitost s koordinatama izvan raspona (400) i ne zove servis")
    void createTrip_landmarkWithInvalidCoordinates_returns400() throws Exception {
        String json = """
            {
                "title": "Dubrovnik Tour", "description": "Historic tour", "price": 30.00, "maxParticipants": 15,
                "landmarks": [ {"name": "Krivi", "description": "d", "latitude": 123.0, "longitude": 18.1} ]
            }
            """;

        mockMvc.perform(post("/api/trips").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['landmarks[0].latitude']").value("Latitude must be between -90 and 90"));

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("POST /api/trips odbija koordinate glavne lokacije izvan raspona (400)")
    void createTrip_tripCoordinatesOutOfRange_returns400() throws Exception {
        String json = """
            {"title": "T", "description": "D", "price": 30.00, "maxParticipants": 15,
             "location": "X", "latitude": 45.0, "longitude": 200.0}
            """;

        mockMvc.perform(post("/api/trips").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.longitude").value("Longitude must be between -180 and 180"));

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("PUT /api/trips/{id} sa znamenitostima prosljeđuje listu servisu")
    void updateTrip_withLandmarks_returns200() throws Exception {
        String json = """
            {"landmarks": [ {"name": "Nova", "description": "d", "latitude": 45.8, "longitude": 15.9} ]}
            """;
        when(tripService.updateTrip(eq(100L), any(UpdateTripRequest.class)))
                .thenReturn(TripDetailsResponse.builder().id(100L).build());

        mockMvc.perform(put("/api/trips/100").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());

        ArgumentCaptor<UpdateTripRequest> captor = ArgumentCaptor.forClass(UpdateTripRequest.class);
        verify(tripService).updateTrip(eq(100L), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(1, captor.getValue().getLandmarks().size());
    }

    @Test
    @DisplayName("PUT /api/trips/{id} bez polja landmarks šalje null (postojeće znamenitosti ostaju)")
    void updateTrip_withoutLandmarksField_passesNull() throws Exception {
        when(tripService.updateTrip(eq(100L), any(UpdateTripRequest.class)))
                .thenReturn(TripDetailsResponse.builder().id(100L).build());

        mockMvc.perform(put("/api/trips/100").contentType(MediaType.APPLICATION_JSON).content("{\"price\": 40}"))
                .andExpect(status().isOk());

        ArgumentCaptor<UpdateTripRequest> captor = ArgumentCaptor.forClass(UpdateTripRequest.class);
        verify(tripService).updateTrip(eq(100L), captor.capture());
        org.junit.jupiter.api.Assertions.assertNull(captor.getValue().getLandmarks());
    }

    @Test
    @DisplayName("PUT /api/trips/{id} odbija znamenitost bez naziva i s nevaljanom koordinatom (400)")
    void updateTrip_invalidLandmark_returns400() throws Exception {
        String json = """
            {"landmarks": [ {"description": "d", "latitude": 45.8, "longitude": -181.0} ]}
            """;

        mockMvc.perform(put("/api/trips/100").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['landmarks[0].name']").value("Landmark name is required"))
                .andExpect(jsonPath("$.fieldErrors['landmarks[0].longitude']").value("Longitude must be between -180 and 180"));

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("POST /api/trips vraća 400 s porukom kad servis odbije koordinate")
    void createTrip_serviceRejectsCoordinates_returns400WithMessage() throws Exception {
        String json = """
            {"title": "T", "description": "D", "price": 30.00, "maxParticipants": 15, "location": "X", "poiCoordinates": "abc"}
            """;
        when(tripService.createTrip(any(CreateTripRequest.class)))
                .thenThrow(new touristAgency.exceptions.BadRequestException("Coordinates must be numbers in the format 'latitude, longitude'"));

        mockMvc.perform(post("/api/trips").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Coordinates must be numbers in the format 'latitude, longitude'"));
    }

    @Test
    @DisplayName("DELETE /api/trips/{id} vraća 200 OK i broj otkazanih rezervacija")
    void deleteTrip_returns200AndCancelledCount() throws Exception {
        when(tripService.deleteTrip(100L)).thenReturn(3);

        mockMvc.perform(delete("/api/trips/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledReservations").value(3));
    }

    @Test
    @DisplayName("GET /api/trips/{id}/calculate-price vraća 200 OK s točnim iznosom")
    void calculatePrice_returns200() throws Exception {
        PriceCalculationResponse calc = PriceCalculationResponse.builder()
                .tripId(100L)
                .numberOfParticipants(2)
                .grandTotal(new BigDecimal("50.00"))
                .build();

        when(tripService.calculatePrice(100L, 2, null)).thenReturn(calc);

        mockMvc.perform(get("/api/trips/100/calculate-price?participants=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grandTotal").value(50.00));
    }

    @Test
    @DisplayName("POST /api/trips s nevaljanim koordinatama znamenitosti vraća 400")
    void createTrip_invalidLandmarkCoordinates_returns400() throws Exception {
        String jsonPayload = """
          {
              "title": "Zagreb Tour",
              "description": "Historic tour",
              "categoryId": 1,
              "durationMinutes": 120,
              "price": 30.00,
              "maxParticipants": 15,
              "landmarks": [
                  {
                      "name": "Katedrala",
                      "description": "Opis",
                      "latitude": 95.0,
                      "longitude": 15.9
                  }
              ]
          }
          """;

        mockMvc.perform(post("/api/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("PUT /api/trips/{id} s nevaljanim koordinatama znamenitosti vraća 400")
    void updateTrip_invalidLandmarkCoordinates_returns400() throws Exception {
        String jsonPayload = """
          {
              "title": "Zagreb Tour",
              "landmarks": [
                  {
                      "name": "Katedrala",
                      "description": "Opis",
                      "latitude": 45.8,
                      "longitude": 200.0
                  }
              ]
          }
          """;

        mockMvc.perform(put("/api/trips/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("DELETE /api/trips/{id}/sessions/{sessionId} vraća 200 OK i broj otkazanih rezervacija")
    void cancelTripSession_returns200AndCancelledCount() throws Exception {
        when(tripService.cancelSession(100L, 502L)).thenReturn(2);

        mockMvc.perform(delete("/api/trips/100/sessions/502"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledReservations").value(2));
    }

    @Test
    @DisplayName("GET /api/trips/{id}/cancel-preview vraća 200 OK i podatke za ADMIN korisnika")
    void getTripCancelPreview_whenAdmin_returns200() throws Exception {
        when(currentUserService.requireRole(eq(token), eq(Role.ADMIN))).thenReturn(new AppUser());
        when(tripService.getTripCancelPreview(100L))
                .thenReturn(new CancelPreviewResponse(2L, 3L, 7L));

        mockMvc.perform(get("/api/trips/100/cancel-preview").principal(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").value(2))
                .andExpect(jsonPath("$.reservations").value(3))
                .andExpect(jsonPath("$.persons").value(7));
    }

    @Test
    @DisplayName("GET /api/trips/{id}/cancel-preview vraća 401 bez prijave")
    void getTripCancelPreview_whenUnauthenticated_returns401() throws Exception {
        when(currentUserService.requireRole(isNull(), eq(Role.ADMIN)))
                .thenThrow(new UnauthorizedException("User is not logged in"));

        mockMvc.perform(get("/api/trips/100/cancel-preview"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("GET /api/trips/{id}/cancel-preview vraća 403 za korisnika koji nije ADMIN")
    void getTripCancelPreview_whenNotAdmin_returns403() throws Exception {
        when(currentUserService.requireRole(eq(token), eq(Role.ADMIN)))
                .thenThrow(new ForbiddenException("User does not have the required role"));

        mockMvc.perform(get("/api/trips/100/cancel-preview").principal(token))
                .andExpect(status().isForbidden());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("GET /api/trips/{id}/sessions/{sessionId}/cancel-preview vraća 200 za ADMIN korisnika")
    void getSessionCancelPreview_whenAdmin_returns200() throws Exception {
        when(currentUserService.requireRole(eq(token), eq(Role.ADMIN))).thenReturn(new AppUser());
        when(tripService.getSessionCancelPreview(100L, 502L))
                .thenReturn(new CancelPreviewResponse(1L, 2L, 5L));

        mockMvc.perform(get("/api/trips/100/sessions/502/cancel-preview").principal(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").value(1))
                .andExpect(jsonPath("$.reservations").value(2))
                .andExpect(jsonPath("$.persons").value(5));
    }

    @Test
    @DisplayName("GET /api/trips/{id}/sessions/{sessionId}/cancel-preview vraća 401 bez prijave i 403 kad nije ADMIN")
    void getSessionCancelPreview_whenUnauthorizedOrForbidden_rejectsRequest() throws Exception {
        when(currentUserService.requireRole(isNull(), eq(Role.ADMIN)))
                .thenThrow(new UnauthorizedException("User is not logged in"));

        mockMvc.perform(get("/api/trips/100/sessions/502/cancel-preview"))
                .andExpect(status().isUnauthorized());

        when(currentUserService.requireRole(eq(token), eq(Role.ADMIN)))
                .thenThrow(new ForbiddenException("User does not have the required role"));

        mockMvc.perform(get("/api/trips/100/sessions/502/cancel-preview").principal(token))
                .andExpect(status().isForbidden());

        verifyNoInteractions(tripService);
    }
}