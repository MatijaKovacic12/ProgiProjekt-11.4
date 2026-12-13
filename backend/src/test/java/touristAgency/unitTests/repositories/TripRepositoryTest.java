package touristAgency.unitTests.repositories;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import touristAgency.models.Category;
import touristAgency.models.LocationType;
import touristAgency.models.Trip;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TripRepositoryTest extends RepositoryTestBase {

    @Autowired
    private EntityManager em;

    private List<Trip> searchAll(int requiredSeats) {
        return trips.search(now, null, null, null, null, null, null, null, null, requiredSeats);
    }

    /** Isprazni persistence context da se izlet stvarno učita iz baze, a ne iz memorije. */
    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void findWithDetailsById_loadsCategoryServicesAndLocations() {   // FR-3
        flushAndClear();
        Trip loaded = trips.findWithDetailsById(trip.getId()).orElseThrow();

        assertEquals("Planinarenje", loaded.getCategory().getName());
        assertEquals(1, loaded.getAdditionalServices().size());
        assertEquals(4, loaded.getLocations().size());
    }

    @Test
    void findWithDetailsById_doesNotDuplicateLocationsWithMultipleServices() {
        trip.getAdditionalServices().add(gear);
        trips.saveAndFlush(trip);
        flushAndClear();

        Trip loaded = trips.findWithDetailsById(trip.getId()).orElseThrow();

        assertEquals(2, loaded.getAdditionalServices().size());
        assertEquals(4, loaded.getLocations().size());
    }

    @Test
    void findByActiveTrueOrderByNameAsc_returnsActiveTrips() {
        assertEquals(List.of("Plitvice"),
                trips.findByActiveTrueOrderByNameAsc().stream().map(Trip::getName).toList());
    }

    @Test
    void findByActiveTrueOrderByNameAsc_excludesInactiveTrips() {
        trip.setActive(false);
        trips.saveAndFlush(trip);

        assertTrue(trips.findByActiveTrueOrderByNameAsc().isEmpty());
    }

    @Test
    void search_withoutFilters_returnsTripWithUpcomingSession() {
        assertEquals(1, searchAll(1).size());
    }

    @Test
    void search_withAllMatchingFilters_returnsTrip() {
        List<Trip> result = trips.search(now, now, now.plusDays(7), "plitvi", hiking.getId(),
                60, 300, new BigDecimal("10"), new BigDecimal("100"), 3);
        assertEquals(1, result.size());
    }

    @Test
    void search_requiredSeats_countsOnlyNonCancelledReservations() {
        // max 10, potvrđeno 7, otkazano 2 -> slobodno 3
        assertEquals(1, searchAll(3).size());
        assertEquals(0, searchAll(4).size());
    }

    @Test
    void search_byLocation_matchesMainLocationOnly() {
        assertEquals(1, trips.search(now, null, null, "PLITVI", null, null, null, null, null, 1).size());
        // "Kolodvor" je polazište, ne glavna lokacija
        assertEquals(0, trips.search(now, null, null, "Kolodvor", null, null, null, null, null, 1).size());
    }

    @Test
    void search_byDateRange_excludesTripWithoutSessionsInRange() {
        assertEquals(0, trips.search(now, now.plusDays(5), null, null, null, null, null, null, null, 1).size());
        assertEquals(0, trips.search(now, null, now.plusDays(1), null, null, null, null, null, null, 1).size());
    }

    @Test
    void search_byCategoryDurationAndPrice_filtersOut() {
        assertEquals(0, trips.search(now, null, null, null, -1L, null, null, null, null, 1).size());
        assertEquals(0, trips.search(now, null, null, null, null, 300, null, null, null, 1).size());
        assertEquals(0, trips.search(now, null, null, null, null, null, 120, null, null, 1).size());
        assertEquals(0, trips.search(now, null, null, null, null, null, null, new BigDecimal("60"), null, 1).size());
        assertEquals(0, trips.search(now, null, null, null, null, null, null, null, new BigDecimal("40"), 1).size());
    }

    @Test
    void search_ignoresTripsWithOnlyPastSessions() {
        Trip old = new Trip();
        old.setName("Stari izlet");
        old.setDescription("Samo prošli termini");
        old.setCategory(hiking);
        old.setDurationMinutes(60);
        old.setPrice(new BigDecimal("10.00"));
        old.setMaxParticipants(10);
        trips.save(old);
        session(old, now.minusDays(10));

        List<String> names = searchAll(1).stream().map(Trip::getName).toList();
        assertEquals(List.of("Plitvice"), names);
    }

    @Test
    void search_excludesInactiveTrip() {
        trip.setActive(false);
        trips.saveAndFlush(trip);

        assertTrue(searchAll(1).isEmpty());
    }

    @Test
    void search_excludesTripWhoseOnlyUpcomingSessionIsInactive() {
        upcoming.setActive(false);
        tripSessions.saveAndFlush(upcoming);

        assertTrue(searchAll(1).isEmpty());
    }


    // ---------------------------------------------------------------------
    // searchPage: pretraga + paginacija
    // ---------------------------------------------------------------------

    /** Izlet s glavnom lokacijom i jednim budućim terminom. */
    private Trip tripWithSession(String name, Category category, int durationMinutes, String price,
                                 int maxParticipants, String mainLocation, OffsetDateTime start) {
        Trip t = new Trip();
        t.setName(name);
        t.setDescription("Opis izleta " + name);
        t.setCategory(category);
        t.setDurationMinutes(durationMinutes);
        t.setPrice(new BigDecimal(price));
        t.setMaxParticipants(maxParticipants);
        t.setRequiredGuides(1);
        t.addLocation(location(mainLocation, LocationType.MAIN, 45.0, 15.0));
        trips.save(t);
        session(t, start);
        return t;
    }

    private Page<Trip> page(String search, String location, Long categoryId, Integer minDuration, Integer maxDuration,
                            BigDecimal minPrice, BigDecimal maxPrice, int seats, OffsetDateTime from, OffsetDateTime to,
                            Pageable pageable) {
        return trips.searchPage(now, from, to, search, location, categoryId, minDuration, maxDuration,
                minPrice, maxPrice, seats, pageable);
    }

    private Page<Trip> pageAll(Pageable pageable) {
        return page(null, null, null, null, null, null, null, 1, null, null, pageable);
    }

    @Test
    void searchPage_tripsWithSameName_areNeitherRepeatedNorSkippedBetweenPages() {
        for (int i = 0; i < 6; i++) {
            tripWithSession("Isto ime", hiking, 120, "20.00", 10, "Zagreb", now.plusDays(2));
        }
        // ukupno 7 izleta (6 + Plitvice), stranice od po 3
        Set<Long> seen = new HashSet<>();
        List<Long> order = new ArrayList<>();
        for (int p = 0; p < 3; p++) {
            Page<Trip> result = pageAll(PageRequest.of(p, 3));
            assertEquals(7, result.getTotalElements());
            assertEquals(3, result.getTotalPages());
            result.getContent().forEach(t -> {
                seen.add(t.getId());
                order.add(t.getId());
            });
        }

        assertEquals(7, order.size());
        assertEquals(7, seen.size());
    }

    @Test
    void searchPage_sortsByNameThenId() {
        Trip b1 = tripWithSession("Beta", hiking, 120, "20.00", 10, "Zagreb", now.plusDays(2));
        Trip b2 = tripWithSession("Beta", hiking, 120, "20.00", 10, "Zagreb", now.plusDays(2));
        Trip a = tripWithSession("Alfa", hiking, 120, "20.00", 10, "Zagreb", now.plusDays(2));

        List<Long> ids = pageAll(PageRequest.of(0, 10)).getContent().stream().map(Trip::getId).toList();

        assertEquals(List.of(a.getId(), b1.getId(), b2.getId(), trip.getId()), ids);
    }

    @Test
    void searchPage_secondPageFindsTripThatIsNotOnTheFirstPage() {
        // izlet koji bi u običnoj abecednoj listi bio na kasnijoj stranici mora se naći pretragom
        for (int i = 0; i < 20; i++) {
            tripWithSession("Izlet " + String.format("%02d", i), hiking, 120, "20.00", 10, "Zagreb", now.plusDays(2));
        }
        Trip target = tripWithSession("Zadnji izlet", hiking, 120, "20.00", 10, "Dubrovnik", now.plusDays(2));

        Page<Trip> result = page("zadnji", null, null, null, null, null, null, 1, null, null, PageRequest.of(0, 15));

        assertEquals(1, result.getTotalElements());
        assertEquals(target.getId(), result.getContent().get(0).getId());
    }

    @Test
    void searchPage_returnsOnlyTripsMatchingAllCriteria() {
        Category water = new Category();
        water.setName("Vodeni sportovi");
        categories.save(water);

        Trip match = tripWithSession("Rafting Cetina", water, 180, "45.00", 8, "Omiš", now.plusDays(4));
        tripWithSession("Rafting skup", water, 180, "95.00", 8, "Omiš", now.plusDays(4));         // preskupo
        tripWithSession("Rafting dugi", water, 400, "45.00", 8, "Omiš", now.plusDays(4));         // predugo
        tripWithSession("Rafting drugdje", water, 180, "45.00", 8, "Split", now.plusDays(4));     // druga lokacija
        tripWithSession("Rafting mali", water, 180, "45.00", 3, "Omiš", now.plusDays(4));         // premalo mjesta
        tripWithSession("Rafting kasno", water, 180, "45.00", 8, "Omiš", now.plusDays(40));       // izvan raspona datuma
        tripWithSession("Planinarenje Omiš", hiking, 180, "45.00", 8, "Omiš", now.plusDays(4));   // druga kategorija

        Page<Trip> result = page("rafting", "omiš", water.getId(), 120, 240,
                null, new BigDecimal("50"), 5, now, now.plusDays(10), PageRequest.of(0, 15));

        assertEquals(1, result.getTotalElements());
        assertEquals(match.getId(), result.getContent().get(0).getId());
    }

    @Test
    void searchPage_searchTextMatchesNameDescriptionAndLandmark() {
        assertEquals(1, page("plitvice", null, null, null, null, null, null, 1, null, null, PageRequest.of(0, 5)).getTotalElements());
        assertEquals(1, page("SLAPOVI", null, null, null, null, null, null, 1, null, null, PageRequest.of(0, 5)).getTotalElements());
        assertEquals(1, page("kozjak", null, null, null, null, null, null, 1, null, null, PageRequest.of(0, 5)).getTotalElements());
        assertEquals(0, page("nepostojeće", null, null, null, null, null, null, 1, null, null, PageRequest.of(0, 5)).getTotalElements());
    }

    @Test
    void searchPage_requiredSeats_excludesTripsWithoutFutureSessionWithEnoughFreeSeats() {
        // Plitvice: max 10, potvrđeno 7 -> slobodno 3
        tripWithSession("Veliki", hiking, 120, "20.00", 30, "Zagreb", now.plusDays(2));
        Trip past = tripWithSession("Samo prošli", hiking, 120, "20.00", 30, "Zagreb", now.minusDays(5));

        List<String> forTwo = page(null, null, null, null, null, null, null, 2, null, null, PageRequest.of(0, 10))
                .getContent().stream().map(Trip::getName).toList();
        List<String> forTen = page(null, null, null, null, null, null, null, 10, null, null, PageRequest.of(0, 10))
                .getContent().stream().map(Trip::getName).toList();

        assertEquals(List.of("Plitvice", "Veliki"), forTwo);
        assertEquals(List.of("Veliki"), forTen);
        assertTrue(forTwo.stream().noneMatch(n -> n.equals(past.getName())));
    }

    @Test
    void searchPage_totalElementsMatchesNumberOfFilteredTrips() {
        for (int i = 0; i < 4; i++) {
            tripWithSession("Jeftin " + i, hiking, 120, "10.00", 10, "Zagreb", now.plusDays(2));
        }
        tripWithSession("Skup", hiking, 120, "200.00", 10, "Zagreb", now.plusDays(2));

        Page<Trip> result = page(null, null, null, null, null, null, new BigDecimal("30"), 1, null, null, PageRequest.of(0, 2));

        assertEquals(4, result.getTotalElements());
        assertEquals(2, result.getTotalPages());
        assertEquals(2, result.getContent().size());
    }
}
