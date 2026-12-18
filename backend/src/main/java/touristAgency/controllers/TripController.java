package touristAgency.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import touristAgency.dto.CreateTripRequest;
import touristAgency.dto.CreateTripSessionRequest;
import touristAgency.dto.LocationResponse;
import touristAgency.dto.PriceCalculationResponse;
import touristAgency.dto.TripDetailsResponse;
import touristAgency.dto.TripSearchCriteria;
import touristAgency.dto.TripSessionResponse;
import touristAgency.dto.TripSummaryResponse;
import touristAgency.dto.UpdateTripRequest;
import touristAgency.services.TripService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import touristAgency.dto.CancelPreviewResponse;
import touristAgency.dto.CancelResultResponse;
import touristAgency.models.Role;
import touristAgency.services.CurrentUserService;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping(value = "/api/trips", produces = MediaType.APPLICATION_JSON_VALUE)
@CrossOrigin(origins = "*")
public class TripController {

    private final TripService tripService;
    private final CurrentUserService currentUserService;

    // CONSTRUCTOR INJECTION (zahtjev iz zadatka):
    public TripController(TripService tripService, CurrentUserService currentUserService) {
        this.tripService = tripService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public ResponseEntity<List<TripSummaryResponse>> getAllTrips(@ModelAttribute TripSearchCriteria criteria) {
        List<TripSummaryResponse> trips = (criteria != null && criteria.hasFilters())
                ? tripService.searchTrips(criteria)
                : tripService.getAllTrips();

        return ResponseEntity.ok(trips);
    }


    /** Isti kriteriji kao GET /api/trips, uz paginaciju (page, size). */
    @GetMapping("/paged")
    public ResponseEntity<Page<TripSummaryResponse>> getTripsPage(
            @ModelAttribute TripSearchCriteria criteria,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {

        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be greater than or equal to 0");
        if (size <= 0 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and 100");

        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(tripService.searchTripsPage(criteria, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TripDetailsResponse> getTripById(@PathVariable Long id) {
        TripDetailsResponse tripDetails = tripService.getTripById(id);
        return ResponseEntity.ok(tripDetails);
    }


    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TripDetailsResponse> createTrip(@Valid @RequestBody CreateTripRequest request) {
        TripDetailsResponse createdTrip = tripService.createTrip(request);
        URI locationUri = URI.create("/api/trips/" + createdTrip.getId());
        return ResponseEntity.created(locationUri).body(createdTrip);
    }


    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TripDetailsResponse> updateTrip(@PathVariable Long id,
                                                          @Valid @RequestBody UpdateTripRequest request) {
        TripDetailsResponse updatedTrip = tripService.updateTrip(id, request);
        return ResponseEntity.ok(updatedTrip);
    }


    @GetMapping("/{id}/cancel-preview")
    public ResponseEntity<CancelPreviewResponse> getTripCancelPreview(@PathVariable Long id,
                                                                      OAuth2AuthenticationToken token) {
        currentUserService.requireRole(token, Role.ADMIN);
        return ResponseEntity.ok(tripService.getTripCancelPreview(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<CancelResultResponse> deleteTrip(@PathVariable Long id) {
        int cancelled = tripService.deleteTrip(id);
        return ResponseEntity.ok(new CancelResultResponse(cancelled));
    }


    @GetMapping("/{id}/sessions")
    public ResponseEntity<List<TripSessionResponse>> getTripSessions(@PathVariable Long id) {
        List<TripSessionResponse> sessions = tripService.getSessionsForTrip(id);
        return ResponseEntity.ok(sessions);
    }


    @PostMapping(value = "/{id}/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TripSessionResponse> addTripSession(@PathVariable Long id,
                                                              @Valid @RequestBody CreateTripSessionRequest request) {
        TripSessionResponse createdSession = tripService.addSessionToTrip(id, request);
        URI sessionUri = URI.create("/api/trips/" + id + "/sessions/" + createdSession.getId());
        return ResponseEntity.created(sessionUri).body(createdSession);
    }

    @GetMapping("/{id}/sessions/{sessionId}/cancel-preview")
    public ResponseEntity<CancelPreviewResponse> getSessionCancelPreview(@PathVariable Long id,
                                                                         @PathVariable Long sessionId,
                                                                         OAuth2AuthenticationToken token) {
        currentUserService.requireRole(token, Role.ADMIN);
        return ResponseEntity.ok(tripService.getSessionCancelPreview(id, sessionId));
    }

    @DeleteMapping("/{id}/sessions/{sessionId}")
    public ResponseEntity<CancelResultResponse> cancelTripSession(@PathVariable Long id,
                                                                  @PathVariable Long sessionId) {
        int cancelled = tripService.cancelSession(id, sessionId);
        return ResponseEntity.ok(new CancelResultResponse(cancelled));
    }


    @GetMapping("/{id}/landmarks")
    public ResponseEntity<List<LocationResponse>> getLandmarks(
            @PathVariable Long id,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon,
            @RequestParam(defaultValue = "100.0") Double radiusMeters) {

        List<LocationResponse> landmarks = (lat != null && lon != null)
                ? tripService.getLandmarksNearby(id, lat, lon, radiusMeters)
                : tripService.getLandmarksForTrip(id);

        return ResponseEntity.ok(landmarks);
    }


    @GetMapping("/{id}/calculate-price")
    public ResponseEntity<PriceCalculationResponse> calculatePrice(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int participants,
            @RequestParam(required = false) List<Long> serviceIds) {

        PriceCalculationResponse calculation = tripService.calculatePrice(id, participants, serviceIds);
        return ResponseEntity.ok(calculation);
    }
}