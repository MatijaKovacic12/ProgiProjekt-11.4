package touristAgency.unitTests.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import touristAgency.dto.CreateTripRequest;
import touristAgency.dto.CreateTripSessionRequest;
import touristAgency.dto.LandmarkRequest;
import touristAgency.dto.PriceCalculationResponse;
import touristAgency.dto.TripSearchCriteria;
import touristAgency.dto.TripDetailsResponse;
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
import touristAgency.services.ReservationService;
import touristAgency.services.TripService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.mockito.ArgumentCaptor;
import touristAgency.dto.LandmarkRequest;

import touristAgency.dto.CancelPreviewResponse;
import touristAgency.repositories.projection.CancelPreview;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private LocationRepository locationRepository;

    @Mock
    private TripSessionRepository tripSessionRepository;

    @Mock
    private AdditionalServiceRepository additionalServiceRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private ReservationService reservationService;


    @Spy
    private TripMapper tripMapper = new TripMapper();

    @InjectMocks
    private TripService tripService;

    private Category testCategory;
    private Trip testTrip;
    private Location testMainLocation;
    private Location testDepartureLocation;
    private AdditionalService testService;

    @BeforeEach
    void setUp() {
        testCategory = new Category();
        testCategory.setId(1L);
        testCategory.setName("City tour");

        testService = new AdditionalService();
        testService.setId(10L);
        testService.setName("Audio guide");
        testService.setPrice(new BigDecimal("8.00"));

        testTrip = new Trip();
        testTrip.setId(100L);
        testTrip.setName("Zagreb Historic Walking Tour");
        testTrip.setDescription("A guided walking tour through Zagreb.");
        testTrip.setCategory(testCategory);
        testTrip.setDurationMinutes(150);
        testTrip.setPrice(new BigDecimal("25.00"));
        testTrip.setMaxParticipants(18);
        testTrip.setRequiredGuides(1);
        testTrip.setActive(true);
        testTrip.setAdditionalServices(new HashSet<>(Set.of(testService)));

        testMainLocation = new Location();
        testMainLocation.setId(201L);
        testMainLocation.setName("Zagreb, Croatia");
        testMainLocation.setType(LocationType.MAIN);
        testMainLocation.setTrip(testTrip);
        testMainLocation.setLatitude(new BigDecimal("45.8131"));
        testMainLocation.setLongitude(new BigDecimal("15.9775"));

        testDepartureLocation = new Location();
        testDepartureLocation.setId(202L);
        testDepartureLocation.setName("Ban Jelačić Square, Zagreb");
        testDepartureLocation.setType(LocationType.DEPARTURE);
        testDepartureLocation.setTrip(testTrip);
        testDepartureLocation.setLatitude(new BigDecimal("45.8131"));
        testDepartureLocation.setLongitude(new BigDecimal("15.9775"));
    }

    @Test
    @DisplayName("getAllTrips vraća mapirane aktivne izlete")
    void getAllTrips_returnsListOfTrips() {
        when(tripRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(testTrip));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.DEPARTURE))
                .thenReturn(Optional.of(testDepartureLocation));
        when(tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(eq(100L), any(OffsetDateTime.class)))
                .thenReturn(Collections.emptyList());

        List<TripSummaryResponse> result = tripService.getAllTrips();

        assertThat(result).hasSize(1);
        TripSummaryResponse item = result.get(0);
        assertThat(item.getId()).isEqualTo(100L);
        assertThat(item.getTitle()).isEqualTo("Zagreb Historic Walking Tour");
        assertThat(item.getActivityCategory()).isEqualTo("City tour");
        assertThat(item.getDuration()).isEqualTo("2.5 hours");
        assertThat(item.getLocation()).isEqualTo("Zagreb, Croatia");
        assertThat(item.getDeparturePoint()).isEqualTo("Ban Jelačić Square, Zagreb");
        assertThat(item.getPrice()).isEqualByComparingTo("25.00");
        assertThat(item.getLatitude()).isEqualByComparingTo("45.8131");
        assertThat(item.getLongitude()).isEqualByComparingTo("15.9775");
    }

    @Test
    @DisplayName("getTripsPage vraća traženu stranicu mapiranih izleta")
    void getTripsPage_returnsPageOfTrips() {
        Pageable pageable = PageRequest.of(1, 15);
        Page<Trip> tripPage = new PageImpl<>(List.of(testTrip), pageable, 16);

        when(tripRepository.findByActiveTrueOrderByNameAsc(pageable)).thenReturn(tripPage);
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.DEPARTURE))
                .thenReturn(Optional.of(testDepartureLocation));
        when(tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(eq(100L), any(OffsetDateTime.class)))
                .thenReturn(Collections.emptyList());

        Page<TripSummaryResponse> result = tripService.getTripsPage(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getTitle()).isEqualTo("Zagreb Historic Walking Tour");
        assertThat(result.getNumber()).isEqualTo(1);
        assertThat(result.getTotalElements()).isEqualTo(16);
        assertThat(result.getTotalPages()).isEqualTo(2);
    }

    // ---------------------------------------------------------------------
    // searchTripsPage: kriteriji + paginacija
    // ---------------------------------------------------------------------

    private Page<Trip> emptyTripPage(Pageable pageable) {
        return new PageImpl<>(List.of(), pageable, 0);
    }

    @Test
    @DisplayName("searchTripsPage bez kriterija vraća sve aktivne izlete (stranicu), bez pretrage")
    void searchTripsPage_withoutCriteria_returnsAllActiveTrips() {
        Pageable pageable = PageRequest.of(0, 15);
        when(tripRepository.findByActiveTrueOrderByNameAsc(pageable)).thenReturn(emptyTripPage(pageable));

        Page<TripSummaryResponse> result = tripService.searchTripsPage(new TripSearchCriteria(), pageable);

        assertThat(result.getContent()).isEmpty();
        verify(tripRepository, never()).searchPage(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                anyInt(), any());
    }

    @Test
    @DisplayName("searchTripsPage prosljeđuje sve kriterije i Pageable repozitoriju")
    void searchTripsPage_withCriteria_passesAllCriteriaAndPageable() {
        Pageable pageable = PageRequest.of(2, 15);
        OffsetDateTime from = OffsetDateTime.now().plusDays(1);
        OffsetDateTime to = OffsetDateTime.now().plusDays(9);
        TripSearchCriteria criteria = TripSearchCriteria.builder()
                .search("grad").location("Zagreb").categoryId(5L)
                .dateFrom(from).dateTo(to)
                .minDuration(60).maxDuration(240)
                .minPrice(new BigDecimal("10")).maxPrice(new BigDecimal("50"))
                .requiredSeats(4)
                .build();

        when(tripRepository.searchPage(any(OffsetDateTime.class), eq(from), eq(to), eq("grad"), eq("Zagreb"), eq(5L),
                eq(60), eq(240), eq(new BigDecimal("10")), eq(new BigDecimal("50")), eq(4), eq(pageable)))
                .thenReturn(emptyTripPage(pageable));

        Page<TripSummaryResponse> result = tripService.searchTripsPage(criteria, pageable);

        assertThat(result.getContent()).isEmpty();
        verify(tripRepository).searchPage(any(OffsetDateTime.class), eq(from), eq(to), eq("grad"), eq("Zagreb"), eq(5L),
                eq(60), eq(240), eq(new BigDecimal("10")), eq(new BigDecimal("50")), eq(4), eq(pageable));
    }

    @Test
    @DisplayName("searchTripsPage vraća ukupan broj rezultata iz repozitorija (totalElements) i mapirane izlete")
    void searchTripsPage_returnsTotalElementsAndMappedTrips() {
        Pageable pageable = PageRequest.of(1, 15);
        TripSearchCriteria criteria = TripSearchCriteria.builder().location("Zagreb").build();

        when(tripRepository.searchPage(any(), any(), any(), any(), eq("Zagreb"), any(), any(), any(), any(), any(),
                eq(1), eq(pageable))).thenReturn(new PageImpl<>(List.of(testTrip), pageable, 16));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.DEPARTURE))
                .thenReturn(Optional.of(testDepartureLocation));
        when(tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(eq(100L), any(OffsetDateTime.class)))
                .thenReturn(Collections.emptyList());

        Page<TripSummaryResponse> result = tripService.searchTripsPage(criteria, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getTitle()).isEqualTo("Zagreb Historic Walking Tour");
        assertThat(result.getTotalElements()).isEqualTo(16);
        assertThat(result.getTotalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("searchTripsPage bez zadanog broja osoba traži 1 slobodno mjesto")
    void searchTripsPage_withoutRequiredSeats_defaultsToOne() {
        Pageable pageable = PageRequest.of(0, 15);
        TripSearchCriteria criteria = TripSearchCriteria.builder().search("grad").build();
        when(tripRepository.searchPage(any(), any(), any(), eq("grad"), any(), any(), any(), any(), any(), any(),
                eq(1), eq(pageable))).thenReturn(emptyTripPage(pageable));

        tripService.searchTripsPage(criteria, pageable);

        verify(tripRepository).searchPage(any(), any(), any(), eq("grad"), any(), any(), any(), any(), any(), any(),
                eq(1), eq(pageable));
    }

    @Test
    @DisplayName("searchTripsPage kategoriju po nazivu pretvara u id, a nepoznatu kategoriju ne ignorira")
    void searchTripsPage_resolvesCategoryByName() {
        Pageable pageable = PageRequest.of(0, 15);
        Category adventure = new Category();
        adventure.setId(7L);
        adventure.setName("Adventure");

        when(categoryRepository.findByNameIgnoreCase("Adventure")).thenReturn(Optional.of(adventure));
        when(categoryRepository.findByNameIgnoreCase("Nepoznata")).thenReturn(Optional.empty());
        when(tripRepository.searchPage(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                anyInt(), eq(pageable))).thenReturn(emptyTripPage(pageable));

        tripService.searchTripsPage(TripSearchCriteria.builder().category("Adventure").build(), pageable);
        tripService.searchTripsPage(TripSearchCriteria.builder().category("Nepoznata").build(), pageable);

        verify(tripRepository).searchPage(any(), any(), any(), any(), any(), eq(7L), any(), any(), any(), any(),
                anyInt(), eq(pageable));
        // nepoznata kategorija -> id koji ne postoji, pa nema rezultata (ne smije vratiti izlete svih kategorija)
        verify(tripRepository).searchPage(any(), any(), any(), any(), any(), eq(-1L), any(), any(), any(), any(),
                anyInt(), eq(pageable));
    }

    @Test
    @DisplayName("searchTripsPage odbija obrnute raspone i broj osoba manji od 1 (400)")
    void searchTripsPage_invalidRanges_throwBadRequest() {
        Pageable pageable = PageRequest.of(0, 15);
        OffsetDateTime now = OffsetDateTime.now();

        List<TripSearchCriteria> invalid = List.of(
                TripSearchCriteria.builder().minDuration(300).maxDuration(100).build(),
                TripSearchCriteria.builder().minPrice(new BigDecimal("60")).maxPrice(new BigDecimal("10")).build(),
                TripSearchCriteria.builder().dateFrom(now.plusDays(5)).dateTo(now.plusDays(1)).build(),
                TripSearchCriteria.builder().requiredSeats(0).build());

        for (TripSearchCriteria criteria : invalid) {
            assertThatThrownBy(() -> tripService.searchTripsPage(criteria, pageable))
                    .isInstanceOf(BadRequestException.class);
        }

        verify(tripRepository, never()).searchPage(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                anyInt(), any());
    }

    @Test
    @DisplayName("getTripById vraća pune detalje i točan broj slobodnih mjesta")
    void getTripById_whenTripExists_returnsTripDetails() {
        TripSession session = new TripSession();
        session.setId(301L);
        session.setTrip(testTrip);
        session.setStartTime(OffsetDateTime.now().plusDays(2));
        session.setEndTime(OffsetDateTime.now().plusDays(2).plusMinutes(150));
        session.setActive(true);

        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.DEPARTURE))
                .thenReturn(Optional.of(testDepartureLocation));
        when(tripSessionRepository.findByTripIdAndActiveTrueAndStartTimeAfterOrderByStartTimeAsc(eq(100L), any(OffsetDateTime.class)))
                .thenReturn(List.of(session));


        when(reservationRepository.sumBookedSeats(301L)).thenReturn(3L);
        when(locationRepository.findByTripIdAndTypeOrderByNameAsc(100L, LocationType.LANDMARK))
                .thenReturn(Collections.emptyList());

        TripDetailsResponse response = tripService.getTripById(100L);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(100L);
        assertThat(response.getAdditionalServices()).hasSize(1);
        assertThat(response.getAdditionalServices().get(0).getName()).isEqualTo("Audio guide");
        assertThat(response.getScheduledSessions()).hasSize(1);

        assertThat(response.getScheduledSessions().get(0).getAvailableSeats()).isEqualTo(15L);
        assertThat(response.getLatitude()).isEqualByComparingTo("45.8131");
        assertThat(response.getLongitude()).isEqualByComparingTo("15.9775");
    }

    @Test
    @DisplayName("getTripById baca ResourceNotFoundException kada izlet ne postoji")
    void getTripById_whenTripNotFound_throwsException() {
        when(tripRepository.findWithDetailsById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.getTripById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Trip with id 999 not found");
    }

    @Test
    @DisplayName("getTripById baca ResourceNotFoundException kada je izlet deaktiviran (soft-deleted)")
    void getTripById_whenTripInactive_throwsException() {
        testTrip.setActive(false);
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        assertThatThrownBy(() -> tripService.getTripById(100L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("is not active");
    }

    @Test
    @DisplayName("createTrip uspješno sprema izlet i njegove lokacije")
    void createTrip_withValidData_savesAndReturnsTrip() {
        CreateTripRequest request = CreateTripRequest.builder()
                .title("Plitvice Lakes Tour")
                .description("Explore national park.")
                .categoryId(1L)
                .durationMinutes(300)
                .price(new BigDecimal("65.00"))
                .maxParticipants(12)
                .requiredGuideCount(2)
                .location("Plitvice Lakes National Park")
                .departurePoint("Entrance 1")
                .latitude(new BigDecimal("44.8654"))
                .longitude(new BigDecimal("15.5820"))
                .build();

        Trip savedTrip = new Trip();
        savedTrip.setId(101L);
        savedTrip.setName("Plitvice Lakes Tour");
        savedTrip.setDescription("Explore national park.");
        savedTrip.setCategory(testCategory);
        savedTrip.setDurationMinutes(300);
        savedTrip.setPrice(new BigDecimal("65.00"));
        savedTrip.setMaxParticipants(12);
        savedTrip.setRequiredGuides(2);
        savedTrip.setActive(true);
        savedTrip.setAdditionalServices(Collections.emptySet());

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(testCategory));
        when(tripRepository.save(any(Trip.class))).thenReturn(savedTrip);
        when(tripRepository.findWithDetailsById(101L)).thenReturn(Optional.of(savedTrip));

        TripDetailsResponse result = tripService.createTrip(request);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(101L);
        assertThat(result.getTitle()).isEqualTo("Plitvice Lakes Tour");
        verify(tripRepository).save(any(Trip.class));


        verify(locationRepository, org.mockito.Mockito.atLeastOnce()).save(any(Location.class));
    }

    @Test
    @DisplayName("createTrip baca BadRequestException kada nedostaje naziv izleta")
    void createTrip_missingTitle_throwsException() {
        CreateTripRequest request = CreateTripRequest.builder()
                .description("No title provided")
                .price(new BigDecimal("10.00"))
                .maxParticipants(5)
                .build();

        assertThatThrownBy(() -> tripService.createTrip(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("name/title is required");

        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip baca BadRequestException kada kategorija s danim ID-jem ne postoji")
    void createTrip_unknownCategoryId_throwsException() {
        CreateTripRequest request = CreateTripRequest.builder()
                .title("Tour")
                .description("Description")
                .categoryId(99L)
                .price(new BigDecimal("10.00"))
                .maxParticipants(5)
                .build();

        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.createTrip(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("99");

        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip ne stvara novu kategoriju kada naziv kategorije ne postoji")
    void createTrip_unknownCategoryName_throwsExceptionAndDoesNotCreateCategory() {
        CreateTripRequest request = CreateTripRequest.builder()
                .title("Tour")
                .description("Description")
                .activityCategory("Paragliding")
                .price(new BigDecimal("10.00"))
                .maxParticipants(5)
                .build();

        when(categoryRepository.findByNameIgnoreCase("Paragliding")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.createTrip(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Paragliding");

        verify(categoryRepository, never()).save(any());
        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip baca BadRequestException kada neka dodatna usluga ne postoji")
    void createTrip_unknownAdditionalServiceId_throwsException() {
        CreateTripRequest request = CreateTripRequest.builder()
                .title("Tour")
                .description("Description")
                .categoryId(1L)
                .price(new BigDecimal("10.00"))
                .maxParticipants(5)
                .additionalServiceIds(List.of(10L, 77L))
                .build();

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(testCategory));
        when(additionalServiceRepository.findAllById(any())).thenReturn(List.of(testService));

        assertThatThrownBy(() -> tripService.createTrip(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("[77]");

        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTrip ažurira podatke izleta")
    void updateTrip_whenValid_updatesAndReturnsTrip() {
        UpdateTripRequest updateRequest = UpdateTripRequest.builder()
                .title("Updated Zagreb Tour")
                .price(new BigDecimal("30.00"))
                .maxParticipants(20)
                .locationName("Zagreb Old City")
                .build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        TripDetailsResponse result = tripService.updateTrip(100L, updateRequest);

        assertThat(result).isNotNull();
        assertThat(testTrip.getName()).isEqualTo("Updated Zagreb Tour");
        assertThat(testTrip.getPrice()).isEqualByComparingTo("30.00");
        assertThat(testTrip.getMaxParticipants()).isEqualTo(20);
        verify(tripRepository).save(testTrip);
    }

    // ---------------------------------------------------------------------
    // znamenitosti i koordinate pri stvaranju / izmjeni izleta
    // ---------------------------------------------------------------------

    private CreateTripRequest.CreateTripRequestBuilder validCreateRequest() {
        return CreateTripRequest.builder()
                .title("Dubrovnik Walls")
                .description("Walk along the city walls.")
                .categoryId(1L)
                .durationMinutes(120)
                .price(new BigDecimal("30.00"))
                .maxParticipants(15)
                .location("Dubrovnik")
                .departurePoint("Pile Gate")
                .latitude(new BigDecimal("42.6412"))
                .longitude(new BigDecimal("18.1105"));
    }

    private LandmarkRequest landmark(String name, String lat, String lon) {
        return LandmarkRequest.builder()
                .name(name)
                .description("Opis: " + name)
                .significance("Značaj: " + name)
                .latitude(new BigDecimal(lat))
                .longitude(new BigDecimal(lon))
                .build();
    }

    private Trip stubCreateFlow() {
        Trip saved = new Trip();
        saved.setId(101L);
        saved.setName("Dubrovnik Walls");
        saved.setDescription("Walk along the city walls.");
        saved.setCategory(testCategory);
        saved.setDurationMinutes(120);
        saved.setPrice(new BigDecimal("30.00"));
        saved.setMaxParticipants(15);
        saved.setRequiredGuides(1);
        saved.setActive(true);
        saved.setAdditionalServices(Collections.emptySet());

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(testCategory));
        when(tripRepository.save(any(Trip.class))).thenReturn(saved);
        when(tripRepository.findWithDetailsById(101L)).thenReturn(Optional.of(saved));
        return saved;
    }

    private List<Location> savedLocations(int expectedSaves) {
        ArgumentCaptor<Location> captor = ArgumentCaptor.forClass(Location.class);
        verify(locationRepository, times(expectedSaves)).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    @DisplayName("createTrip sprema izlet s više znamenitosti i koordinatama glavne lokacije")
    void createTrip_withLandmarks_savesEachLandmark() {
        stubCreateFlow();
        CreateTripRequest request = validCreateRequest()
                .landmarks(List.of(landmark("Stradun", "42.6410", "18.1100"), landmark("Onofrio", "42.6413", "18.1103")))
                .build();

        tripService.createTrip(request);

        List<Location> saved = savedLocations(4); // glavna lokacija + polazište + 2 znamenitosti
        assertThat(saved).filteredOn(l -> l.getType() == LocationType.LANDMARK).hasSize(2)
                .extracting(Location::getName).containsExactlyInAnyOrder("Stradun", "Onofrio");
        Location main = saved.stream().filter(l -> l.getType() == LocationType.MAIN).findFirst().orElseThrow();
        assertThat(main.getLatitude()).isEqualByComparingTo("42.6412");
        assertThat(main.getLongitude()).isEqualByComparingTo("18.1105");
    }

    @Test
    @DisplayName("createTrip bez znamenitosti sprema samo glavnu lokaciju i polazište")
    void createTrip_withoutLandmarks_savesOnlyMainAndDeparture() {
        stubCreateFlow();

        tripService.createTrip(validCreateRequest().build());

        assertThat(savedLocations(2)).extracting(Location::getType)
                .containsExactlyInAnyOrder(LocationType.MAIN, LocationType.DEPARTURE);
    }

    @Test
    @DisplayName("createTrip i dalje prihvaća zastarjeli tekst koordinata 'lat, lon'")
    void createTrip_withLegacyPoiCoordinates_usesThem() {
        stubCreateFlow();
        CreateTripRequest request = validCreateRequest().latitude(null).longitude(null)
                .poiCoordinates("42.6412, 18.1105").build();

        tripService.createTrip(request);

        Location main = savedLocations(2).stream().filter(l -> l.getType() == LocationType.MAIN).findFirst().orElseThrow();
        assertThat(main.getLatitude()).isEqualByComparingTo("42.6412");
        assertThat(main.getLongitude()).isEqualByComparingTo("18.1105");
    }

    @Test
    @DisplayName("createTrip odbija nevaljane koordinate (format, raspon, samo jedna vrijednost) i ne sprema ništa")
    void createTrip_invalidCoordinates_throwBadRequestAndSaveNothing() {
        List<CreateTripRequest> invalid = List.of(
                validCreateRequest().latitude(null).longitude(null).poiCoordinates("abc, def").build(),
                validCreateRequest().latitude(null).longitude(null).poiCoordinates("45.8131").build(),
                validCreateRequest().latitude(null).longitude(null).poiCoordinates("45.8, 15.9, 3").build(),
                validCreateRequest().latitude(null).longitude(null).poiCoordinates("91, 15").build(),
                validCreateRequest().latitude(null).longitude(null).poiCoordinates("45, 181").build(),
                validCreateRequest().latitude(new BigDecimal("-90.5")).longitude(new BigDecimal("15")).build(),
                validCreateRequest().latitude(new BigDecimal("45")).longitude(new BigDecimal("180.01")).build(),
                validCreateRequest().latitude(new BigDecimal("45")).longitude(null).build());

        for (CreateTripRequest request : invalid) {
            assertThatThrownBy(() -> tripService.createTrip(request)).isInstanceOf(BadRequestException.class);
        }

        verify(tripRepository, never()).save(any());
        verify(locationRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip odbija izlet s lokacijom a bez koordinata (nema tihe zadane vrijednosti)")
    void createTrip_locationWithoutCoordinates_throwsBadRequest() {
        CreateTripRequest request = validCreateRequest().latitude(null).longitude(null).build();

        assertThatThrownBy(() -> tripService.createTrip(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Coordinates");

        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip odbija znamenitost s nevaljanim koordinatama ili bez obaveznih polja")
    void createTrip_invalidLandmark_throwsBadRequestAndSavesNothing() {
        List<LandmarkRequest> invalid = List.of(
                landmark("Krivi lat", "123.0", "18.1"),
                landmark("Krivi lon", "42.6", "-181"),
                LandmarkRequest.builder().name("Bez opisa").latitude(new BigDecimal("42")).longitude(new BigDecimal("18")).build(),
                LandmarkRequest.builder().description("Bez naziva").latitude(new BigDecimal("42")).longitude(new BigDecimal("18")).build(),
                LandmarkRequest.builder().name("Bez lon").description("d").latitude(new BigDecimal("42")).build());

        for (LandmarkRequest lm : invalid) {
            CreateTripRequest request = validCreateRequest()
                    .landmarks(List.of(landmark("Dobra", "42.6", "18.1"), lm)).build();
            assertThatThrownBy(() -> tripService.createTrip(request)).isInstanceOf(BadRequestException.class);
        }

        verify(tripRepository, never()).save(any());
        verify(locationRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTrip zamjenjuje postojeće znamenitosti novima")
    void updateTrip_withLandmarks_replacesExistingLandmarks() {
        Location old1 = new Location();
        old1.setId(301L);
        old1.setName("Stara 1");
        old1.setType(LocationType.LANDMARK);
        Location old2 = new Location();
        old2.setId(302L);
        old2.setName("Stara 2");
        old2.setType(LocationType.LANDMARK);
        testTrip.addLocation(old1);
        testTrip.addLocation(old2);

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));
        when(locationRepository.findByTripIdAndTypeOrderByNameAsc(100L, LocationType.LANDMARK))
                .thenReturn(List.of(old1, old2));

        UpdateTripRequest request = UpdateTripRequest.builder()
                .landmarks(List.of(landmark("Nova", "45.8", "15.9")))
                .build();

        tripService.updateTrip(100L, request);

        verify(locationRepository).deleteAll(List.of(old1, old2));
        assertThat(testTrip.getLocations()).doesNotContain(old1, old2);
        List<Location> saved = savedLocations(1);
        assertThat(saved.get(0).getName()).isEqualTo("Nova");
        assertThat(saved.get(0).getType()).isEqualTo(LocationType.LANDMARK);
        assertThat(saved.get(0).getTrip()).isSameAs(testTrip);
    }

    @Test
    @DisplayName("updateTrip s praznom listom znamenitosti briše sve postojeće")
    void updateTrip_withEmptyLandmarkList_removesAllLandmarks() {
        Location old = new Location();
        old.setId(301L);
        old.setType(LocationType.LANDMARK);
        testTrip.addLocation(old);

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));
        when(locationRepository.findByTripIdAndTypeOrderByNameAsc(100L, LocationType.LANDMARK))
                .thenReturn(List.of(old));

        tripService.updateTrip(100L, UpdateTripRequest.builder().landmarks(List.of()).build());

        verify(locationRepository).deleteAll(List.of(old));
        verify(locationRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTrip bez polja landmarks ne dira postojeće znamenitosti")
    void updateTrip_withoutLandmarksField_keepsExistingLandmarks() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        tripService.updateTrip(100L, UpdateTripRequest.builder().price(new BigDecimal("31.00")).build());

        verify(locationRepository, never()).deleteAll(any());
        verify(locationRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateTrip odbija nevaljane koordinate i znamenitosti prije ikakve izmjene")
    void updateTrip_invalidCoordinatesOrLandmark_throwBadRequestAndChangeNothing() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));

        List<UpdateTripRequest> invalid = List.of(
                UpdateTripRequest.builder().title("Novo ime").latitude(new BigDecimal("95")).longitude(new BigDecimal("15")).build(),
                UpdateTripRequest.builder().title("Novo ime").latitude(new BigDecimal("45")).longitude(new BigDecimal("-200")).build(),
                UpdateTripRequest.builder().title("Novo ime").latitude(new BigDecimal("45")).build(),
                UpdateTripRequest.builder().title("Novo ime").landmarks(List.of(landmark("Kriva", "45", "999"))).build());

        for (UpdateTripRequest request : invalid) {
            assertThatThrownBy(() -> tripService.updateTrip(100L, request)).isInstanceOf(BadRequestException.class);
        }

        assertThat(testTrip.getName()).isEqualTo("Zagreb Historic Walking Tour");
        verify(tripRepository, never()).save(any());
        verify(locationRepository, never()).save(any());
        verify(locationRepository, never()).deleteAll(any());
    }

    @Test
    @DisplayName("updateTrip mijenja koordinate glavne lokacije")
    void updateTrip_withCoordinates_updatesMainLocation() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        tripService.updateTrip(100L, UpdateTripRequest.builder()
                .latitude(new BigDecimal("43.5081")).longitude(new BigDecimal("16.4402")).build());

        assertThat(testMainLocation.getLatitude()).isEqualByComparingTo("43.5081");
        assertThat(testMainLocation.getLongitude()).isEqualByComparingTo("16.4402");
        verify(locationRepository).save(testMainLocation);
    }

    @Test
    @DisplayName("updateTrip novo mjesto polaska bez koordinata preuzima koordinate glavne lokacije, ne zadani grad")
    void updateTrip_newDeparturePointWithoutCoordinates_usesMainLocationCoordinates() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.MAIN))
                .thenReturn(Optional.of(testMainLocation));
        when(locationRepository.findFirstByTripIdAndType(100L, LocationType.DEPARTURE))
                .thenReturn(Optional.empty());
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        tripService.updateTrip(100L, UpdateTripRequest.builder().departurePoint("Glavni kolodvor").build());

        List<Location> saved = savedLocations(1);
        assertThat(saved.get(0).getType()).isEqualTo(LocationType.DEPARTURE);
        assertThat(saved.get(0).getLatitude()).isEqualByComparingTo("45.8131");
        assertThat(saved.get(0).getLongitude()).isEqualByComparingTo("15.9775");
    }

    @Test
    @DisplayName("deleteTrip provodi meko brisanje na izletu i njegovim terminima te otkazuje rezervacije budućih termina")
    void deleteTrip_softDeletesTripAndSessions() {
        TripSession session = new TripSession();
        session.setId(401L);
        session.setTrip(testTrip);
        session.setActive(true);
        session.setStartTime(OffsetDateTime.now().plusDays(5));

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripSessionRepository.findByTripIdAndActiveTrueOrderByStartTimeAsc(100L))
                .thenReturn(List.of(session));
        when(tripSessionRepository.findByIdForUpdate(401L)).thenReturn(Optional.of(session));

        tripService.deleteTrip(100L);


        assertThat(testTrip.isActive()).isFalse();
        assertThat(session.isActive()).isFalse();
        verify(tripRepository).save(testTrip);
        verify(tripSessionRepository).save(session);
        verify(reservationService).cancelAllForSession(401L);
    }

    @Test
    @DisplayName("deleteTrip otkazuje rezervacije svih budućih termina, a termin koji je već počeo samo deaktivira")
    void deleteTrip_cancelsReservationsOnlyForSessionsThatHaveNotStarted() {
        TripSession future1 = new TripSession();
        future1.setId(401L);
        future1.setTrip(testTrip);
        future1.setActive(true);
        future1.setStartTime(OffsetDateTime.now().plusDays(2));

        TripSession future2 = new TripSession();
        future2.setId(402L);
        future2.setTrip(testTrip);
        future2.setActive(true);
        future2.setStartTime(OffsetDateTime.now().plusDays(9));

        TripSession started = new TripSession();
        started.setId(403L);
        started.setTrip(testTrip);
        started.setActive(true);
        started.setStartTime(OffsetDateTime.now().minusHours(1));

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripSessionRepository.findByTripIdAndActiveTrueOrderByStartTimeAsc(100L))
                .thenReturn(List.of(started, future1, future2));
        when(tripSessionRepository.findByIdForUpdate(401L)).thenReturn(Optional.of(future1));
        when(tripSessionRepository.findByIdForUpdate(402L)).thenReturn(Optional.of(future2));
        when(tripSessionRepository.findByIdForUpdate(403L)).thenReturn(Optional.of(started));

        tripService.deleteTrip(100L);

        assertThat(future1.isActive()).isFalse();
        assertThat(future2.isActive()).isFalse();
        assertThat(started.isActive()).isFalse();
        verify(reservationService).cancelAllForSession(401L);
        verify(reservationService).cancelAllForSession(402L);
        verify(reservationService, never()).cancelAllForSession(403L);
    }

    @Test
    @DisplayName("addSessionToTrip uspješno dodaje termin s automatski izračunatim završetkom")
    void addSessionToTrip_whenValid_createsSession() {
        OffsetDateTime startTime = OffsetDateTime.now().plusDays(5);
        CreateTripSessionRequest request = CreateTripSessionRequest.builder()
                .startTime(startTime)
                .build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripSessionRepository.existsByTripIdAndStartTimeAndActiveTrue(100L, startTime)).thenReturn(false);

        TripSession savedSession = new TripSession();
        savedSession.setId(501L);
        savedSession.setTrip(testTrip);
        savedSession.schedule(startTime);
        savedSession.setActive(true);

        when(tripSessionRepository.save(any(TripSession.class))).thenReturn(savedSession);

        TripSessionResponse response = tripService.addSessionToTrip(100L, request);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(501L);
        assertThat(response.getAvailableSeats()).isEqualTo(18L);
        verify(tripSessionRepository).save(any(TripSession.class));
    }

    @Test
    @DisplayName("addSessionToTrip baca BadRequestException ako je termin u prošlosti")
    void addSessionToTrip_pastStartTime_throwsException() {
        OffsetDateTime pastTime = OffsetDateTime.now().minusHours(2);
        CreateTripSessionRequest request = CreateTripSessionRequest.builder()
                .startTime(pastTime)
                .build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));

        assertThatThrownBy(() -> tripService.addSessionToTrip(100L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Start time must be in the future");

        verify(tripSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancelSession deaktivira termin i otkazuje njegove potvrđene rezervacije")
    void cancelSession_deactivatesSession() {
        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);
        session.setActive(true);
        session.setStartTime(OffsetDateTime.now().plusDays(3));

        when(tripSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(session));

        tripService.cancelSession(100L, 502L);

        assertThat(session.isActive()).isFalse();
        verify(tripSessionRepository).save(session);
        verify(reservationService).cancelAllForSession(502L);
    }

    @Test
    @DisplayName("cancelSession baca 409 (SESSION_ALREADY_CANCELLED) ako je termin već otkazan")
    void cancelSession_alreadyCancelled_throwsConflict() {
        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);
        session.setActive(false);
        session.setStartTime(OffsetDateTime.now().plusDays(3));

        when(tripSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> tripService.cancelSession(100L, 502L))
                .isInstanceOf(BusinessConflictException.class)
                .extracting(e -> ((BusinessConflictException) e).getCode())
                .isEqualTo("SESSION_ALREADY_CANCELLED");

        verify(tripSessionRepository, never()).save(any());
        verify(reservationService, never()).cancelAllForSession(any());
    }

    @Test
    @DisplayName("cancelSession baca 409 (SESSION_ALREADY_STARTED) ako je termin već počeo")
    void cancelSession_alreadyStarted_throwsConflict() {
        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);
        session.setActive(true);
        session.setStartTime(OffsetDateTime.now().minusMinutes(10));

        when(tripSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> tripService.cancelSession(100L, 502L))
                .isInstanceOf(BusinessConflictException.class)
                .extracting(e -> ((BusinessConflictException) e).getCode())
                .isEqualTo("SESSION_ALREADY_STARTED");

        assertThat(session.isActive()).isTrue();
        verify(tripSessionRepository, never()).save(any());
        verify(reservationService, never()).cancelAllForSession(any());
    }

    @Test
    @DisplayName("cancelSession baca BadRequestException ako termin ne pripada izletu")
    void cancelSession_wrongTrip_throwsBadRequest() {
        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);
        session.setActive(true);
        session.setStartTime(OffsetDateTime.now().plusDays(3));

        when(tripSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> tripService.cancelSession(999L, 502L))
                .isInstanceOf(BadRequestException.class);

        verify(reservationService, never()).cancelAllForSession(any());
    }

    @Test
    @DisplayName("calculatePrice točno računa osnovnu cijenu i dodatne usluge za više osoba")
    void calculatePrice_correctlyCalculatesBaseAndAddons() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(additionalServiceRepository.findAllById(List.of(10L))).thenReturn(List.of(testService));


        PriceCalculationResponse calc = tripService.calculatePrice(100L, 3, List.of(10L));

        assertThat(calc).isNotNull();
        assertThat(calc.getNumberOfParticipants()).isEqualTo(3);
        assertThat(calc.getPricePerPerson()).isEqualByComparingTo("25.00");
        assertThat(calc.getBaseTotal()).isEqualByComparingTo("75.00");
        assertThat(calc.getAddonsTotalPerPerson()).isEqualByComparingTo("8.00");
        assertThat(calc.getAddonsTotal()).isEqualByComparingTo("24.00");
        assertThat(calc.getGrandTotal()).isEqualByComparingTo("99.00");
        assertThat(calc.getSelectedServices()).hasSize(1);
    }

    @Test
    @DisplayName("createTrip baca BadRequestException za nevaljane koordinate (raspon i format)")
    void createTrip_invalidCoordinates_throwsBadRequest() {
        CreateTripRequest outOfRange = CreateTripRequest.builder()
                .title("Tour")
                .description("Description")
                .categoryId(1L)
                .price(new BigDecimal("20.00"))
                .maxParticipants(10)
                .location("Zagreb")
                .latitude(new BigDecimal("95.0"))
                .longitude(new BigDecimal("15.9"))
                .build();

        CreateTripRequest badFormat = CreateTripRequest.builder()
                .title("Tour")
                .description("Description")
                .categoryId(1L)
                .price(new BigDecimal("20.00"))
                .maxParticipants(10)
                .location("Zagreb")
                .poiCoordinates("nije-broj, 15.9")
                .build();

        assertThatThrownBy(() -> tripService.createTrip(outOfRange))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> tripService.createTrip(badFormat))
                .isInstanceOf(BadRequestException.class);

        verify(tripRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrip sprema izlet sa znamenitostima")
    void createTrip_withLandmarks_savesLandmarks() {
        LandmarkRequest landmark = LandmarkRequest.builder()
                .name("Katedrala")
                .description("Zagrebačka katedrala")
                .significance("Povijesna građevina")
                .latitude(new BigDecimal("45.8144"))
                .longitude(new BigDecimal("15.9794"))
                .build();

        CreateTripRequest request = CreateTripRequest.builder()
                .title("Zagreb Tour")
                .description("Obilazak grada")
                .categoryId(1L)
                .durationMinutes(120)
                .price(new BigDecimal("30.00"))
                .maxParticipants(15)
                .location("Zagreb")
                .latitude(new BigDecimal("45.8131"))
                .longitude(new BigDecimal("15.9775"))
                .landmarks(List.of(landmark))
                .build();

        Trip savedTrip = new Trip();
        savedTrip.setId(102L);
        savedTrip.setName("Zagreb Tour");
        savedTrip.setDescription("Obilazak grada");
        savedTrip.setCategory(testCategory);
        savedTrip.setDurationMinutes(120);
        savedTrip.setPrice(new BigDecimal("30.00"));
        savedTrip.setMaxParticipants(15);
        savedTrip.setRequiredGuides(1);
        savedTrip.setActive(true);
        savedTrip.setAdditionalServices(Collections.emptySet());

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(testCategory));
        when(tripRepository.save(any(Trip.class))).thenReturn(savedTrip);
        when(tripRepository.findWithDetailsById(102L)).thenReturn(Optional.of(savedTrip));

        tripService.createTrip(request);

        ArgumentCaptor<Location> captor = ArgumentCaptor.forClass(Location.class);
        verify(locationRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .anySatisfy(loc -> {
                    assertThat(loc.getType()).isEqualTo(LocationType.LANDMARK);
                    assertThat(loc.getName()).isEqualTo("Katedrala");
                    assertThat(loc.getLatitude()).isEqualByComparingTo("45.8144");
                });
    }

    @Test
    @DisplayName("updateTrip briše stare znamenitosti i sprema nove")
    void updateTrip_withLandmarks_erasesExistingLandmarks() {
        LandmarkRequest newLandmark = LandmarkRequest.builder()
                .name("Kula Lotrščak")
                .description("Gornji grad")
                .significance("Grički top")
                .latitude(new BigDecimal("45.8145"))
                .longitude(new BigDecimal("15.9733"))
                .build();

        UpdateTripRequest request = UpdateTripRequest.builder()
                .title("Updated Zagreb Tour")
                .landmarks(List.of(newLandmark))
                .build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripRepository.save(testTrip)).thenReturn(testTrip);
        when(tripRepository.findWithDetailsById(100L)).thenReturn(Optional.of(testTrip));

        tripService.updateTrip(100L, request);

        verify(locationRepository, times(2)).findByTripIdAndTypeOrderByNameAsc(
                100L, LocationType.LANDMARK
        );
        verify(locationRepository).deleteAll(anyList());
        ArgumentCaptor<Location> captor = ArgumentCaptor.forClass(Location.class);
        verify(locationRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo(LocationType.LANDMARK);
        assertThat(captor.getValue().getName()).isEqualTo("Kula Lotrščak");
    }

    @Test
    @DisplayName("updateTrip baca BadRequestException za nevaljane koordinate")
    void updateTrip_invalidCoordinates_throwsBadRequest() {
        UpdateTripRequest request = UpdateTripRequest.builder()
                .latitude(new BigDecimal("120.0"))
                .longitude(new BigDecimal("15.9"))
                .build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));

        assertThatThrownBy(() -> tripService.updateTrip(100L, request))
                .isInstanceOf(BadRequestException.class);

        verify(tripRepository, never()).save(any());
    }

    private CancelPreview previewStub(long sessions, long reservations, long persons) {
        return new CancelPreview() {
            @Override public Long getSessions() { return sessions; }
            @Override public Long getReservations() { return reservations; }
            @Override public Long getPersons() { return persons; }
        };
    }

    @Test
    @DisplayName("getTripCancelPreview jednim upitom vraća broj termina, rezervacija i osoba")
    void getTripCancelPreview_returnsCountsFromSingleRepositoryQuery() {
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(reservationRepository.getCancelPreview(eq(100L), isNull(), any(OffsetDateTime.class)))
                .thenReturn(previewStub(2L, 3L, 8L));

        CancelPreviewResponse result = tripService.getTripCancelPreview(100L);

        assertThat(result.sessions()).isEqualTo(2L);
        assertThat(result.reservations()).isEqualTo(3L);
        assertThat(result.persons()).isEqualTo(8L);
        verify(reservationRepository, times(1))
                .getCancelPreview(eq(100L), isNull(), any(OffsetDateTime.class));
    }

    @Test
    @DisplayName("getTripCancelPreview baca 404 kada izlet ne postoji ili je neaktivan")
    void getTripCancelPreview_notFoundOrInactive_throwsNotFound() {
        when(tripRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> tripService.getTripCancelPreview(999L))
                .isInstanceOf(ResourceNotFoundException.class);

        testTrip.setActive(false);
        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        assertThatThrownBy(() -> tripService.getTripCancelPreview(100L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(reservationRepository, never()).getCancelPreview(any(), any(), any());
    }

    @Test
    @DisplayName("getSessionCancelPreview vraća pregled za pojedinačni termin izleta")
    void getSessionCancelPreview_returnsCountsForSession() {
        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);

        when(tripSessionRepository.findById(502L)).thenReturn(Optional.of(session));
        when(reservationRepository.getCancelPreview(eq(100L), eq(502L), any(OffsetDateTime.class)))
                .thenReturn(previewStub(1L, 2L, 5L));

        CancelPreviewResponse result = tripService.getSessionCancelPreview(100L, 502L);

        assertThat(result.sessions()).isEqualTo(1L);
        assertThat(result.reservations()).isEqualTo(2L);
        assertThat(result.persons()).isEqualTo(5L);
    }

    @Test
    @DisplayName("getSessionCancelPreview baca iznimku kad termin ne postoji ili ne pripada izletu")
    void getSessionCancelPreview_missingOrWrongTrip_throwsException() {
        when(tripSessionRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> tripService.getSessionCancelPreview(100L, 999L))
                .isInstanceOf(ResourceNotFoundException.class);

        TripSession session = new TripSession();
        session.setId(502L);
        session.setTrip(testTrip);
        when(tripSessionRepository.findById(502L)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> tripService.getSessionCancelPreview(999L, 502L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("deleteTrip i cancelSession vraćaju ukupan broj otkazanih rezervacija")
    void deleteTripAndCancelSession_returnCancelledReservationsCount() {
        TripSession future1 = new TripSession();
        future1.setId(401L);
        future1.setTrip(testTrip);
        future1.setActive(true);
        future1.setStartTime(OffsetDateTime.now().plusDays(2));

        TripSession future2 = new TripSession();
        future2.setId(402L);
        future2.setTrip(testTrip);
        future2.setActive(true);
        future2.setStartTime(OffsetDateTime.now().plusDays(5));

        when(tripRepository.findById(100L)).thenReturn(Optional.of(testTrip));
        when(tripSessionRepository.findByTripIdAndActiveTrueOrderByStartTimeAsc(100L))
                .thenReturn(List.of(future1, future2));
        when(tripSessionRepository.findByIdForUpdate(401L)).thenReturn(Optional.of(future1));
        when(tripSessionRepository.findByIdForUpdate(402L)).thenReturn(Optional.of(future2));
        when(reservationService.cancelAllForSession(401L)).thenReturn(2);
        when(reservationService.cancelAllForSession(402L)).thenReturn(3);

        assertThat(tripService.deleteTrip(100L)).isEqualTo(5);

        TripSession singleSession = new TripSession();
        singleSession.setId(502L);
        singleSession.setTrip(testTrip);
        singleSession.setActive(true);
        singleSession.setStartTime(OffsetDateTime.now().plusDays(3));
        when(tripSessionRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(singleSession));
        when(reservationService.cancelAllForSession(502L)).thenReturn(4);

        assertThat(tripService.cancelSession(100L, 502L)).isEqualTo(4);
    }
}
