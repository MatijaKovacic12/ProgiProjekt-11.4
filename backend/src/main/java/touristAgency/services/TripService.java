package touristAgency.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import touristAgency.dto.AdditionalServiceResponse;
import touristAgency.dto.CreateTripRequest;
import touristAgency.dto.CreateTripSessionRequest;
import touristAgency.dto.LandmarkRequest;
import touristAgency.dto.LocationResponse;
import touristAgency.dto.PriceCalculationResponse;
import touristAgency.dto.TripDetailsResponse;
import touristAgency.dto.TripSearchCriteria;
import touristAgency.dto.TripSessionResponse;
import touristAgency.dto.TripSummaryResponse;
import touristAgency.dto.UpdateTripRequest;
import touristAgency.exceptions.BadRequestException;
import touristAgency.exceptions.BusinessConflictException;
import touristAgency.exceptions.ResourceNotFoundException;
import touristAgency.mappers.TripMapper;
import touristAgency.models.AdditionalService;
import touristAgency.models.Category;
import touristAgency.models.Location;
import touristAgency.models.LocationType;
import touristAgency.models.Trip;
import touristAgency.models.TripSession;
import touristAgency.repositories.AdditionalServiceRepository;
import touristAgency.repositories.CategoryRepository;
import touristAgency.repositories.LocationRepository;
import touristAgency.repositories.ReservationRepository;
import touristAgency.repositories.TripRepository;
import touristAgency.repositories.TripSessionRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import touristAgency.dto.CancelPreviewResponse;
import touristAgency.repositories.projection.CancelPreview;

@Service
@Transactional
public class TripService {

    private final TripRepository tripRepository;
    private final CategoryRepository categoryRepository;
    private final LocationRepository locationRepository;
    private final TripSessionRepository tripSessionRepository;
    private final AdditionalServiceRepository additionalServiceRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final TripMapper tripMapper;

    // CONSTRUCTOR INJECTION (zahtjev iz zadatka):
    public TripService(TripRepository tripRepository,
                       CategoryRepository categoryRepository,
                       LocationRepository locationRepository,
                       TripSessionRepository tripSessionRepository,
                       AdditionalServiceRepository additionalServiceRepository,
                       ReservationRepository reservationRepository,
                       ReservationService reservationService,
                       TripMapper tripMapper) {
        this.tripRepository = tripRepository;
        this.categoryRepository = categoryRepository;
        this.locationRepository = locationRepository;
        this.tripSessionRepository = tripSessionRepository;
        this.additionalServiceRepository = additionalServiceRepository;
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
        this.tripMapper = tripMapper;
    }

    @Transactional(readOnly = true)
    public List<TripSummaryResponse> getAllTrips() {
        List<Trip> trips = tripRepository.findByActiveTrueOrderByNameAsc();
        return trips.stream()
                .map(this::mapToSummaryResponse)
                .collect(Collectors.toList());
    }


    @Transactional(readOnly = true)
    public Page<TripSummaryResponse> getTripsPage(Pageable pageable) {
        Page<Trip> trips = tripRepository.findByActiveTrueOrderByNameAsc(pageable);
        return trips.map(this::mapToSummaryResponse);
    }


    @Transactional(readOnly = true)
    public List<TripSummaryResponse> searchTrips(TripSearchCriteria criteria) {
        if (criteria == null || !criteria.hasFilters()) {
            return getAllTrips();
        }

        validateCriteria(criteria);

        return tripRepository.searchPage(
                        OffsetDateTime.now(),
                        criteria.getDateFrom(),
                        criteria.getDateTo(),
                        criteria.getSearch(),
                        criteria.getLocation(),
                        resolveCategoryId(criteria),
                        criteria.getMinDuration(),
                        criteria.getMaxDuration(),
                        criteria.getMinPrice(),
                        criteria.getMaxPrice(),
                        requiredSeats(criteria),
                        Pageable.unpaged())
                .stream()
                .map(this::mapToSummaryResponse)
                .collect(Collectors.toList());
    }


    /**
     * Stranica izleta za zadane kriterije (isti kriteriji kao GET /api/trips). Bez ijednog kriterija vraća
     * sve aktivne izlete (to koristi admin), a s kriterijima samo izlete koji ih sve zadovoljavaju i imaju
     * budući termin s dovoljno slobodnih mjesta.
     */
    @Transactional(readOnly = true)
    public Page<TripSummaryResponse> searchTripsPage(TripSearchCriteria criteria, Pageable pageable) {
        if (criteria == null || !criteria.hasFilters()) {
            return getTripsPage(pageable);
        }

        validateCriteria(criteria);

        Page<Trip> trips = tripRepository.searchPage(
                OffsetDateTime.now(),
                criteria.getDateFrom(),
                criteria.getDateTo(),
                criteria.getSearch(),
                criteria.getLocation(),
                resolveCategoryId(criteria),
                criteria.getMinDuration(),
                criteria.getMaxDuration(),
                criteria.getMinPrice(),
                criteria.getMaxPrice(),
                requiredSeats(criteria),
                pageable);

        return trips.map(this::mapToSummaryResponse);
    }

    private Long resolveCategoryId(TripSearchCriteria criteria) {
        if (criteria.getCategoryId() != null) {
            return criteria.getCategoryId();
        }
        if (criteria.getCategory() != null && !criteria.getCategory().isBlank()) {
            // nepoznata kategorija (po nazivu) ne smije ukloniti filtar, inače bi se vratili izleti svih kategorija
            return categoryRepository.findByNameIgnoreCase(criteria.getCategory().trim())
                    .map(Category::getId)
                    .orElse(-1L);
        }
        return null;
    }

    private int requiredSeats(TripSearchCriteria criteria) {
        return criteria.getRequiredSeats() != null ? criteria.getRequiredSeats() : 1;
    }

    private void validateCriteria(TripSearchCriteria c) {
        if (c.getRequiredSeats() != null && c.getRequiredSeats() < 1) {
            throw new BadRequestException("requiredSeats must be at least 1");
        }
        if (c.getMinDuration() != null && c.getMaxDuration() != null && c.getMinDuration() > c.getMaxDuration()) {
            throw new BadRequestException("minDuration must not be greater than maxDuration");
        }
        if (c.getMinPrice() != null && c.getMaxPrice() != null && c.getMinPrice().compareTo(c.getMaxPrice()) > 0) {
            throw new BadRequestException("minPrice must not be greater than maxPrice");
        }
        if (c.getDateFrom() != null && c.getDateTo() != null && c.getDateFrom().isAfter(c.getDateTo())) {
            throw new BadRequestException("dateFrom must not be after dateTo");
        }
    }


    @Transactional(readOnly = true)
    public TripDetailsResponse getTripById(Long id) {
        Trip trip = tripRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + id + " not found"));

        if (!trip.isActive()) {
            throw new ResourceNotFoundException("Trip with id " + id + " is not active");
        }

        Optional<Location> mainLocation = locationRepository.findFirstByTripIdAndType(id, LocationType.MAIN);
        String mainLocName = mainLocation.map(Location::getName).orElse(null);
        BigDecimal latitude = mainLocation.map(Location::getLatitude).orElse(null);
        BigDecimal longitude = mainLocation.map(Location::getLongitude).orElse(null);

        String departurePoint = locationRepository.findFirstByTripIdAndType(id, LocationType.DEPARTURE)
                .map(Location::getName)
                .orElse(null);

        List<AdditionalServiceResponse> services = trip.getAdditionalServices().stream()
                .map(tripMapper::toAdditionalServiceResponse)
                .collect(Collectors.toList());

        List<TripSession> sessions = tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(id, OffsetDateTime.now());
        List<TripSessionResponse> sessionResponses = sessions.stream()
                .map(s -> {
                    long booked = reservationRepository.sumBookedSeats(s.getId());
                    long available = Math.max(0, trip.getMaxParticipants() - booked);
                    return tripMapper.toTripSessionResponse(s, available);
                })
                .collect(Collectors.toList());

        List<LocationResponse> landmarks = locationRepository.findByTripIdAndTypeOrderByNameAsc(id, LocationType.LANDMARK)
                .stream()
                .map(tripMapper::toLocationResponse)
                .collect(Collectors.toList());

        return tripMapper.toDetailsResponse(trip, mainLocName, departurePoint, latitude, longitude, services, sessionResponses, landmarks);

    }



public TripDetailsResponse createTrip(CreateTripRequest request) {
    validateCreateRequest(request);

    String locationName = request.resolveLocationName();
    boolean hasLocation = notBlank(locationName) || notBlank(request.getDeparturePoint());

    // Koordinate se provjeravaju prije spremanja izleta.
    BigDecimal[] coords = resolveCoordinates(
            request.getLatitude(),
            request.getLongitude(),
            request.getPoiCoordinates()
    );

    if (hasLocation && coords == null) {
        throw new BadRequestException(
                "Coordinates (latitude and longitude) are required for the trip location"
        );
    }

    List<Location> landmarkEntities = buildLandmarks(request.getLandmarks());

    Trip trip = new Trip();
    trip.setName(request.resolveName());
    trip.setDescription(request.getDescription());

    Category category = resolveCategory(request.getCategoryId(), request.getActivityCategory());
    trip.setCategory(category);

    Integer duration = request.getDurationMinutes();
    if (duration == null && request.getDuration() != null) {
        duration = tripMapper.parseDurationToMinutes(request.getDuration());
    }
    if (duration == null || duration <= 0) {
        duration = 60;
    }
    trip.setDurationMinutes(duration);

    trip.setPrice(request.getPrice());
    trip.setMaxParticipants(request.getMaxParticipants());
    trip.setRequiredGuides(request.resolveRequiredGuides());
    trip.setActive(true);

    Set<AdditionalService> services = resolveAdditionalServices(
            request.getAdditionalServiceIds(),
            request.getAdditionalServices()
    );
    trip.setAdditionalServices(services);

    Trip savedTrip = tripRepository.save(trip);

    if (notBlank(locationName)) {
        Location mainLoc = new Location();
        mainLoc.setName(locationName);
        mainLoc.setDescription(locationName);
        mainLoc.setSignificance("Main location");
        mainLoc.setLatitude(coords[0]);
        mainLoc.setLongitude(coords[1]);
        mainLoc.setType(LocationType.MAIN);
        mainLoc.setTrip(savedTrip);
        locationRepository.save(mainLoc);
    }

    if (notBlank(request.getDeparturePoint())) {
        Location depLoc = new Location();
        depLoc.setName(request.getDeparturePoint());
        depLoc.setDescription(request.getDeparturePoint());
        depLoc.setSignificance("Departure point");
        depLoc.setLatitude(coords[0]);
        depLoc.setLongitude(coords[1]);
        depLoc.setType(LocationType.DEPARTURE);
        depLoc.setTrip(savedTrip);
        locationRepository.save(depLoc);
    }

    // Spremanje prethodno validiranih znamenitosti.
    for (Location lm : landmarkEntities) {
        lm.setTrip(savedTrip);
        locationRepository.save(lm);
    }

    if (request.getScheduledTimeSlots() != null) {
        for (OffsetDateTime slotTime : request.getScheduledTimeSlots()) {
            if (slotTime != null) {
                TripSession session = new TripSession();
                session.setTrip(savedTrip);
                session.schedule(slotTime);
                session.setActive(true);
                tripSessionRepository.save(session);
            }
        }
    }

    return getTripById(savedTrip.getId());
}




public TripDetailsResponse updateTrip(Long id, UpdateTripRequest request) {
    Trip trip = tripRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + id + " not found"));

    if (!trip.isActive()) {
        throw new ResourceNotFoundException("Cannot update an inactive or deleted trip");
    }

    // Sve što može biti nevaljano provjerava se prije prve izmjene.
    BigDecimal[] coords = resolveCoordinates(
            request.getLatitude(),
            request.getLongitude(),
            request.getPoiCoordinates()
    );

    List<Location> newLandmarks = request.getLandmarks() != null
            ? buildLandmarks(request.getLandmarks())
            : null;

    if (request.resolveName() != null) {
        trip.setName(request.resolveName());
    }
    if (request.getDescription() != null) {
        trip.setDescription(request.getDescription());
    }
    if (request.getCategoryId() != null || request.getActivityCategory() != null) {
        Category category = resolveCategory(request.getCategoryId(), request.getActivityCategory());
        trip.setCategory(category);
    }

    Integer duration = request.getDurationMinutes();
    if (duration == null && request.getDuration() != null) {
        duration = tripMapper.parseDurationToMinutes(request.getDuration());
    }
    if (duration != null && duration > 0) {
        trip.setDurationMinutes(duration);
    }

    if (request.getPrice() != null) {
        trip.setPrice(request.getPrice());
    }
    if (request.getMaxParticipants() != null) {
        trip.setMaxParticipants(request.getMaxParticipants());
    }
    if (request.resolveRequiredGuides() != null) {
        trip.setRequiredGuides(request.resolveRequiredGuides());
    }

    if ((request.getAdditionalServiceIds() != null && !request.getAdditionalServiceIds().isEmpty())
            || (request.getAdditionalServices() != null && !request.getAdditionalServices().isEmpty())) {
        Set<AdditionalService> services = resolveAdditionalServices(
                request.getAdditionalServiceIds(),
                request.getAdditionalServices()
        );
        trip.setAdditionalServices(services);
    }

    Trip savedTrip = tripRepository.save(trip);

    String locationName = request.resolveLocationName();
    Optional<Location> mainLocOpt =
            locationRepository.findFirstByTripIdAndType(id, LocationType.MAIN);

    // Ažuriranje ili stvaranje glavne lokacije.
    if (mainLocOpt.isPresent()) {
        Location mainLoc = mainLocOpt.get();

        if (notBlank(locationName)) {
            mainLoc.setName(locationName);
            mainLoc.setDescription(locationName);
        }

        if (coords != null) {
            mainLoc.setLatitude(coords[0]);
            mainLoc.setLongitude(coords[1]);
        }

        if (notBlank(locationName) || coords != null) {
            locationRepository.save(mainLoc);
        }
    } else if (notBlank(locationName)) {
        if (coords == null) {
            throw new BadRequestException(
                    "Coordinates (latitude and longitude) are required for the main location"
            );
        }

        Location mainLoc = new Location();
        mainLoc.setName(locationName);
        mainLoc.setDescription(locationName);
        mainLoc.setSignificance("Main location");
        mainLoc.setLatitude(coords[0]);
        mainLoc.setLongitude(coords[1]);
        mainLoc.setType(LocationType.MAIN);
        mainLoc.setTrip(savedTrip);

        locationRepository.save(mainLoc);
        mainLocOpt = Optional.of(mainLoc);
    }

    // Ažuriranje ili stvaranje mjesta polaska.
    Optional<Location> depLocOpt =
            locationRepository.findFirstByTripIdAndType(id, LocationType.DEPARTURE);

    if (notBlank(request.getDeparturePoint())) {
        if (depLocOpt.isPresent()) {
            Location depLoc = depLocOpt.get();
            depLoc.setName(request.getDeparturePoint());
            depLoc.setDescription(request.getDeparturePoint());

            if (coords != null) {
                depLoc.setLatitude(coords[0]);
                depLoc.setLongitude(coords[1]);
            }

            locationRepository.save(depLoc);
        } else {
            // Ako koordinate nisu zadane, koristi koordinate glavne lokacije.
            BigDecimal[] depCoords = coords;

            if (depCoords == null && mainLocOpt.isPresent()) {
                Location mainLoc = mainLocOpt.get();

                if (mainLoc.getLatitude() != null && mainLoc.getLongitude() != null) {
                    depCoords = new BigDecimal[]{
                            mainLoc.getLatitude(),
                            mainLoc.getLongitude()
                    };
                }
            }

            if (depCoords == null) {
                throw new BadRequestException(
                        "Coordinates (latitude and longitude) are required for the departure point"
                );
            }

            Location depLoc = new Location();
            depLoc.setName(request.getDeparturePoint());
            depLoc.setDescription(request.getDeparturePoint());
            depLoc.setSignificance("Departure point");
            depLoc.setLatitude(depCoords[0]);
            depLoc.setLongitude(depCoords[1]);
            depLoc.setType(LocationType.DEPARTURE);
            depLoc.setTrip(savedTrip);
            locationRepository.save(depLoc);
        }
    } else if (coords != null && depLocOpt.isPresent()) {
        // Ako se promijene koordinate, ažuriraj i postojeće mjesto polaska.
        Location depLoc = depLocOpt.get();
        depLoc.setLatitude(coords[0]);
        depLoc.setLongitude(coords[1]);
        locationRepository.save(depLoc);
    }

    // null znači da se znamenitosti ne mijenjaju;
    // prazna lista znači da se brišu sve postojeće znamenitosti.
    if (newLandmarks != null) {
        List<Location> oldLandmarks =
                locationRepository.findByTripIdAndTypeOrderByNameAsc(id, LocationType.LANDMARK);

        savedTrip.getLocations().removeAll(oldLandmarks);
        locationRepository.deleteAll(oldLandmarks);

        for (Location lm : newLandmarks) {
            lm.setTrip(savedTrip);
            locationRepository.save(lm);
        }
    }

    return getTripById(savedTrip.getId());
}



    @Transactional(readOnly = true)
    public CancelPreviewResponse getTripCancelPreview(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + tripId + " not found"));

        if (!trip.isActive()) {
            throw new ResourceNotFoundException("Trip with id " + tripId + " is not active");
        }

        CancelPreview preview = reservationRepository.getCancelPreview(tripId, null, OffsetDateTime.now());
        return CancelPreviewResponse.from(preview);
    }

    public int deleteTrip(Long id) {
        Trip trip = tripRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + id + " not found"));

        if (!trip.isActive()) {
            throw new ResourceNotFoundException("Trip with id " + id + " is already inactive");
        }

        trip.setActive(false);
        tripRepository.save(trip);

        int cancelledReservations = 0;
        OffsetDateTime now = OffsetDateTime.now();
        List<TripSession> sessions = tripSessionRepository.findByTripIdAndActiveTrueOrderByStartTimeAsc(id);
        for (TripSession activeSession : sessions) {
            // zaključavanje termina: istodobna rezervacija čeka commit pa vidi da termin više nije aktivan
            TripSession session = tripSessionRepository.findByIdForUpdate(activeSession.getId()).orElse(activeSession);
            session.setActive(false);
            tripSessionRepository.save(session);

            // rezervacije otkazujemo samo za termine koji još nisu počeli; one za termine koji su već održani ostaju
            if (session.getStartTime() != null && session.getStartTime().isAfter(now)) {
                cancelledReservations += reservationService.cancelAllForSession(session.getId());
            }
        }
        return cancelledReservations;
    }


    @Transactional(readOnly = true)
    public List<TripSessionResponse> getSessionsForTrip(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + tripId + " not found"));

        List<TripSession> sessions = tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(tripId, OffsetDateTime.now());
        return sessions.stream()
                .map(s -> {
                    long booked = reservationRepository.sumBookedSeats(s.getId());
                    long available = Math.max(0, trip.getMaxParticipants() - booked);
                    return tripMapper.toTripSessionResponse(s, available);
                })
                .collect(Collectors.toList());
    }


    public TripSessionResponse addSessionToTrip(Long tripId, CreateTripSessionRequest request) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + tripId + " not found"));

        if (!trip.isActive()) {
            throw new BadRequestException("Cannot add sessions to an inactive trip");
        }

        if (request.getStartTime() == null) {
            throw new BadRequestException("Start time is required");
        }

        if (request.getStartTime().isBefore(OffsetDateTime.now())) {
            throw new BadRequestException("Start time must be in the future");
        }

        if (tripSessionRepository.existsByTripIdAndStartTimeAndActiveTrue(tripId, request.getStartTime())) {
            throw new BadRequestException("A session already exists for this trip at the specified start time");
        }

        TripSession session = new TripSession();
        session.setTrip(trip);
        session.schedule(request.getStartTime());
        if (request.getEndTime() != null && request.getEndTime().isAfter(request.getStartTime())) {
            session.setEndTime(request.getEndTime());
        }
        session.setActive(true);

        TripSession savedSession = tripSessionRepository.save(session);
        return tripMapper.toTripSessionResponse(savedSession, (long) trip.getMaxParticipants());
    }


    @Transactional(readOnly = true)
    public CancelPreviewResponse getSessionCancelPreview(Long tripId, Long sessionId) {
        TripSession session = tripSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip session with id " + sessionId + " not found"));

        if (!session.getTrip().getId().equals(tripId)) {
            throw new BadRequestException("Session " + sessionId + " does not belong to trip " + tripId);
        }

        CancelPreview preview = reservationRepository.getCancelPreview(tripId, sessionId, OffsetDateTime.now());
        return CancelPreviewResponse.from(preview);
    }

    public int cancelSession(Long tripId, Long sessionId) {
        // zaključavanje: istodobna rezervacija čeka commit pa vidi da termin više nije aktivan
        TripSession session = tripSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip session with id " + sessionId + " not found"));

        if (!session.getTrip().getId().equals(tripId)) {
            throw new BadRequestException("Session " + sessionId + " does not belong to trip " + tripId);
        }

        if (!session.isActive()) {
            throw new BusinessConflictException("SESSION_ALREADY_CANCELLED", "Termin je već otkazan.");
        }

        if (session.getStartTime() != null && !session.getStartTime().isAfter(OffsetDateTime.now())) {
            throw new BusinessConflictException("SESSION_ALREADY_STARTED",
                    "Termin koji je započeo ne može se otkazati.");
        }

        session.setActive(false);
        tripSessionRepository.save(session);

        return reservationService.cancelAllForSession(sessionId);
    }


    @Transactional(readOnly = true)
    public List<LocationResponse> getLandmarksForTrip(Long tripId) {
        if (!tripRepository.existsById(tripId)) {
            throw new ResourceNotFoundException("Trip with id " + tripId + " not found");
        }
        return locationRepository.findByTripIdAndTypeOrderByNameAsc(tripId, LocationType.LANDMARK)
                .stream()
                .map(tripMapper::toLocationResponse)
                .collect(Collectors.toList());
    }


    @Transactional(readOnly = true)
    public List<LocationResponse> getLandmarksNearby(Long tripId, double lat, double lon, double radiusMeters) {
        if (!tripRepository.existsById(tripId)) {
            throw new ResourceNotFoundException("Trip with id " + tripId + " not found");
        }
        return locationRepository.findLandmarksNearby(tripId, lat, lon, radiusMeters)
                .stream()
                .map(tripMapper::toLocationResponse)
                .collect(Collectors.toList());
    }


    @Transactional(readOnly = true)
    public PriceCalculationResponse calculatePrice(Long tripId, int participants, List<Long> serviceIds) {
        if (participants < 1) {
            throw new BadRequestException("Number of participants must be at least 1");
        }

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip with id " + tripId + " not found"));

        if (participants > trip.getMaxParticipants()) {
            throw new BadRequestException("Participants exceed maximum capacity of " + trip.getMaxParticipants());
        }

        BigDecimal baseTotal = trip.getPrice().multiply(BigDecimal.valueOf(participants));
        BigDecimal addonsTotalPerPerson = BigDecimal.ZERO;
        List<AdditionalServiceResponse> selectedServices = new ArrayList<>();

        if (serviceIds != null && !serviceIds.isEmpty()) {
            List<AdditionalService> services = additionalServiceRepository.findAllById(serviceIds);
            for (AdditionalService s : services) {
                addonsTotalPerPerson = addonsTotalPerPerson.add(s.getPrice());
                selectedServices.add(tripMapper.toAdditionalServiceResponse(s));
            }
        }

        BigDecimal addonsTotal = addonsTotalPerPerson.multiply(BigDecimal.valueOf(participants));
        BigDecimal grandTotal = baseTotal.add(addonsTotal);

        return PriceCalculationResponse.builder()
                .tripId(trip.getId())
                .tripName(trip.getName())
                .numberOfParticipants(participants)
                .pricePerPerson(trip.getPrice())
                .baseTotal(baseTotal)
                .addonsTotalPerPerson(addonsTotalPerPerson)
                .addonsTotal(addonsTotal)
                .grandTotal(grandTotal)
                .selectedServices(selectedServices)
                .build();
    }


private TripSummaryResponse mapToSummaryResponse(Trip trip) {
    Optional<Location> mainLocation =
            locationRepository.findFirstByTripIdAndType(trip.getId(), LocationType.MAIN);

    String mainLocName = mainLocation.map(Location::getName).orElse(null);
    BigDecimal latitude = mainLocation.map(Location::getLatitude).orElse(null);
    BigDecimal longitude = mainLocation.map(Location::getLongitude).orElse(null);

    String departure = locationRepository.findFirstByTripIdAndType(trip.getId(), LocationType.DEPARTURE)
            .map(Location::getName)
            .orElse(null);

    List<TripSession> sessions =
            tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(
                    trip.getId(), OffsetDateTime.now()
            );

    List<String> timeSlots = sessions.stream()
            .map(s -> s.getStartTime() != null ? s.getStartTime().toString() : "")
            .collect(Collectors.toList());

    return tripMapper.toSummaryResponse(
            trip, mainLocName, departure, latitude, longitude, timeSlots
    );
}

    private void validateCreateRequest(CreateTripRequest request) {
        if (request == null) {
            throw new BadRequestException("Request body cannot be null");
        }
        if (request.resolveName() == null || request.resolveName().isBlank()) {
            throw new BadRequestException("Trip name/title is required");
        }
        if (request.getDescription() == null || request.getDescription().isBlank()) {
            throw new BadRequestException("Trip description is required");
        }
        if (request.getPrice() == null || request.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Valid price is required");
        }
        if (request.getMaxParticipants() == null || request.getMaxParticipants() < 1) {
            throw new BadRequestException("Max participants must be at least 1");
        }
    }

    private Category resolveCategory(Long categoryId, String categoryName) {
        if (categoryId != null) {
            return categoryRepository.findById(categoryId)
                    .orElseThrow(() -> new BadRequestException("Category with id " + categoryId + " does not exist"));
        }
        if (categoryName != null && !categoryName.isBlank()) {
            return categoryRepository.findByNameIgnoreCase(categoryName.trim())
                    .orElseThrow(() -> new BadRequestException("Category '" + categoryName.trim() + "' does not exist"));
        }
        throw new BadRequestException("Category id or category name must be provided");
    }

    private Set<AdditionalService> resolveAdditionalServices(List<Long> serviceIds, List<String> serviceNames) {
        Set<AdditionalService> services = new HashSet<>();
        if (serviceIds != null && !serviceIds.isEmpty()) {
            Set<Long> requestedIds = new HashSet<>(serviceIds);
            List<AdditionalService> found = additionalServiceRepository.findAllById(requestedIds);
            if (found.size() != requestedIds.size()) {
                Set<Long> foundIds = found.stream().map(AdditionalService::getId).collect(Collectors.toSet());
                List<Long> missing = requestedIds.stream().filter(id -> !foundIds.contains(id)).sorted().toList();
                throw new BadRequestException("Additional services with ids " + missing + " do not exist");
            }
            services.addAll(found);
        }
        if (serviceNames != null && !serviceNames.isEmpty()) {
            for (String name : serviceNames) {
                services.add(additionalServiceRepository.findByNameIgnoreCase(name.trim())
                        .orElseThrow(() -> new BadRequestException("Additional service '" + name.trim() + "' does not exist")));
            }
        }
        return services;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static final BigDecimal MAX_LAT = new BigDecimal("90");
    private static final BigDecimal MAX_LON = new BigDecimal("180");

    /**
     * Koordinate iz zahtjeva: latitude + longitude, a ako njih nema, zastarjeli tekst "lat, lon".
     * Vraća null kad koordinate uopće nisu zadane. Neispravan format, samo jedna vrijednost ili vrijednost izvan
     * raspona (lat [-90, 90], lon [-180, 180]) odbijaju se s BadRequestException; nikad se ne koristi zadana vrijednost.
     */
    private BigDecimal[] resolveCoordinates(BigDecimal latitude, BigDecimal longitude, String poiCoordinates) {
        if (latitude != null || longitude != null) {
            if (latitude == null || longitude == null) {
                throw new BadRequestException("Both latitude and longitude must be provided");
            }
            return validatedCoordinates(latitude, longitude);
        }
        if (poiCoordinates == null || poiCoordinates.isBlank()) {
            return null;
        }
        return parseCoordinates(poiCoordinates);
    }

    private BigDecimal[] parseCoordinates(String poiCoordinates) {
        String[] parts = poiCoordinates.split(",", -1);
        if (parts.length != 2) {
            throw new BadRequestException("Coordinates must be in the format 'latitude, longitude'");
        }
        try {
            return validatedCoordinates(new BigDecimal(parts[0].trim()), new BigDecimal(parts[1].trim()));
        } catch (NumberFormatException e) {
            throw new BadRequestException("Coordinates must be numbers in the format 'latitude, longitude'");
        }
    }

    private BigDecimal[] validatedCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude.abs().compareTo(MAX_LAT) > 0) {
            throw new BadRequestException("Latitude must be between -90 and 90");
        }
        if (longitude.abs().compareTo(MAX_LON) > 0) {
            throw new BadRequestException("Longitude must be between -180 and 180");
        }
        return new BigDecimal[]{latitude, longitude};
    }

    /** Pretvara zahtjeve u znamenitosti (LANDMARK); provjerava obavezna polja i koordinate. */
    private List<Location> buildLandmarks(List<LandmarkRequest> requests) {
        List<Location> result = new ArrayList<>();
        if (requests == null) {
            return result;
        }
        for (LandmarkRequest req : requests) {
            if (req == null) {
                throw new BadRequestException("Landmark must not be empty");
            }
            if (!notBlank(req.getName())) {
                throw new BadRequestException("Landmark name is required");
            }
            if (!notBlank(req.getDescription())) {
                throw new BadRequestException("Landmark description is required for '" + req.getName() + "'");
            }
            if (req.getLatitude() == null || req.getLongitude() == null) {
                throw new BadRequestException("Landmark '" + req.getName() + "' needs both latitude and longitude");
            }
            BigDecimal[] c = validatedCoordinates(req.getLatitude(), req.getLongitude());

            Location lm = new Location();
            lm.setName(req.getName().trim());
            lm.setDescription(req.getDescription().trim());
            lm.setSignificance(notBlank(req.getSignificance()) ? req.getSignificance().trim() : null);
            lm.setLatitude(c[0]);
            lm.setLongitude(c[1]);
            lm.setType(LocationType.LANDMARK);
            result.add(lm);
        }
        return result;
    }
}
