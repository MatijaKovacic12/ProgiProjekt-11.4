package touristAgency.unitTests.repositories;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import touristAgency.models.Reservation;
import touristAgency.models.ReservationStatus;
import touristAgency.repositories.projection.StatisticsSummary;
import touristAgency.repositories.projection.TopItem;
import touristAgency.repositories.projection.TripOccupancy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import touristAgency.repositories.projection.CancelPreview;
public class ReservationRepositoryTest extends RepositoryTestBase {
    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @Autowired private EntityManager em;

    private OffsetDateTime from() { return now.minusDays(10); }
    private OffsetDateTime to()   { return now.plusDays(10); }

    @Test
    void save_setsDefaultStatusConfirmed() {
        Reservation r = new Reservation();
        r.setCustomer(customer);
        r.setTripSession(upcoming);
        r.setNumberOfPeople(1);
        r.setTotalPrice(new BigDecimal("50.00"));
        assertEquals(ReservationStatus.CONFIRMED, reservations.saveAndFlush(r).getStatus());
    }

    @Test
    void sumBookedSeats_ignoresCancelledReservations() {
        assertEquals(7, reservations.sumBookedSeats(upcoming.getId()));
        assertEquals(1, reservations.sumBookedSeats(inProgress.getId()));
    }

    @Test
    void sumBookedSeats_returnsZeroForSessionWithoutReservations() {
        assertEquals(0, reservations.sumBookedSeats(session(trip, now.plusDays(20)).getId()));
    }

    @Test
    void findByCustomerId_returnsAllReservationsOfCustomer() {
        List<Reservation> mine = reservations.findByCustomerIdOrderByCreatedAtDesc(customer.getId());

        assertEquals(4, mine.size());
        assertTrue(reservations.findByCustomerIdOrderByCreatedAtDesc(admin.getId()).isEmpty());
    }

    @Test
    void findDetailsById_loadsTripSessionAndServices() {
        Reservation r = reservations.findDetailsById(upcomingRes.getId()).orElseThrow();

        assertEquals("Plitvice", r.getTripSession().getTrip().getName());
        assertEquals(1, r.getReservationAdditionalServices().size());
        assertEquals("Prijevoz", r.getReservationAdditionalServices().iterator().next().getAdditionalService().getName());
    }

    @Test
    void findByCustomerId_doesNotDuplicateAddonsWhenTripHasSeveralLocations() {
        // trip ima 4 lokacije; EntityGraph dohvaća lokacije i usluge zajedno (kartezijev produkt)
        upcomingRes.addAdditionalService(gear, 7);
        reservations.saveAndFlush(upcomingRes);
        em.clear();

        Reservation r = reservations.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).stream()
                .filter(x -> x.getId().equals(upcomingRes.getId())).findFirst().orElseThrow();

        assertEquals(2, r.getReservationAdditionalServices().size());
        assertEquals(2, r.getReservationAdditionalServices().stream()
                .map(x -> x.getAdditionalService().getName()).distinct().count());
    }

    @Test
    void findDetailsById_doesNotDuplicateAddonsWhenTripHasSeveralLocations() {
        upcomingRes.addAdditionalService(gear, 7);
        reservations.saveAndFlush(upcomingRes);
        em.clear();

        Reservation r = reservations.findDetailsById(upcomingRes.getId()).orElseThrow();

        assertEquals(2, r.getReservationAdditionalServices().size());
    }

    @Test
    void searchAdmin_searchesNameAndEmailCaseInsensitive() {
        assertEquals(4, reservations.searchAdminWithoutDate(null, null, null, "ANA", PAGE).getTotalElements());
        assertEquals(4, reservations.searchAdminWithoutDate(null, null, null, "horvat", PAGE).getTotalElements());
        assertEquals(4, reservations.searchAdminWithoutDate(null, null, null, "@test.hr", PAGE).getTotalElements());
        assertEquals(0, reservations.searchAdminWithoutDate(null, null, null, "nepostoji", PAGE).getTotalElements());
    }

    @Test
    void findActiveInProgress_returnsOnlyConfirmedReservationOfRunningSession() {
        List<Reservation> active = reservations.findActiveInProgress(customer.getId(), now);

        assertEquals(1, active.size());
        assertEquals(inProgressRes.getId(), active.get(0).getId());
    }

    @Test
    void markFinished_completesOnlyConfirmedReservationsOfEndedSessions() {
        assertEquals(1, reservations.markFinished(now));

        assertEquals(ReservationStatus.COMPLETED, reservations.findById(pastRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CONFIRMED, reservations.findById(inProgressRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CONFIRMED, reservations.findById(upcomingRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CANCELLED, reservations.findById(cancelledRes.getId()).orElseThrow().getStatus());
    }

    @Test
    void cancelAllForSession_cancelsOnlyConfirmedReservationsOfThatSession() {
        assertEquals(1, reservations.cancelAllForSession(upcoming.getId(), now));

        assertEquals(ReservationStatus.CANCELLED, reservations.findById(upcomingRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CANCELLED, reservations.findById(cancelledRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CONFIRMED, reservations.findById(inProgressRes.getId()).orElseThrow().getStatus());
        assertEquals(ReservationStatus.CONFIRMED, reservations.findById(pastRes.getId()).orElseThrow().getStatus());
        assertEquals(0, reservations.sumBookedSeats(upcoming.getId()));
    }

    @Test
    void findByTripSessionIdAndStatus_returnsOnlyMatchingReservationsOfThatSession() {
        List<Reservation> confirmed = reservations.findByTripSessionIdAndStatus(upcoming.getId(), ReservationStatus.CONFIRMED);

        assertEquals(1, confirmed.size());
        assertEquals(upcomingRes.getId(), confirmed.get(0).getId());
        assertEquals(1, reservations.findByTripSessionIdAndStatus(upcoming.getId(), ReservationStatus.CANCELLED).size());
    }

    @Test
    void cancelAllForSession_setsUpdatedAt() {
        OffsetDateTime cancelTime = now.plusMinutes(5);
        reservations.cancelAllForSession(upcoming.getId(), cancelTime);

        Reservation r = reservations.findById(upcomingRes.getId()).orElseThrow();
        assertEquals(cancelTime.toInstant(), r.getUpdatedAt().toInstant());
    }

    @Test
    void getStatisticsSummary_countsAndRevenueExcludeCancelled() {
        StatisticsSummary summary = reservations.getStatisticsSummary(from(), to());

        assertEquals(3L, summary.getReservationCount());
        assertEquals(1L, summary.getCancelledCount());
        assertEquals(0, new BigDecimal("615.00").compareTo(summary.getRevenue()));
    }

    @Test
    void getStatisticsSummary_emptyPeriodReturnsZeros() {
        StatisticsSummary summary = reservations.getStatisticsSummary(now.plusYears(1), now.plusYears(2));

        assertEquals(0L, summary.getReservationCount());
        assertEquals(0L, summary.getCancelledCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.getRevenue()));
    }

    @Test
    void getTripOccupancy_calculatesCapacityAndPercent() {
        List<TripOccupancy> occupancy = reservations.getTripOccupancy(from(), to());

        assertEquals(1, occupancy.size());
        TripOccupancy o = occupancy.get(0);
        assertEquals(trip.getId(), o.getTripId());
        assertEquals("Plitvice", o.getName());
        assertEquals(3L, o.getSessionCount());
        assertEquals(30L, o.getCapacity());
        assertEquals(12L, o.getBookedPeople());
        assertEquals(40.0, o.getOccupancyPercent().doubleValue(), 0.001);
    }

    @Test
    void getTripOccupancy_includesSessionsWithoutReservations() {
        session(trip, now.plusDays(5));

        TripOccupancy o = reservations.getTripOccupancy(from(), to()).get(0);
        assertEquals(4L, o.getSessionCount());
        assertEquals(40L, o.getCapacity());
        assertEquals(30.0, o.getOccupancyPercent().doubleValue(), 0.001);
    }

    @Test
    void getTripOccupancy_excludesInactiveSessions() {
        inProgress.setActive(false);
        tripSessions.saveAndFlush(inProgress);

        TripOccupancy o = reservations.getTripOccupancy(from(), to()).get(0);
        // ostaju upcoming (7) i past (4)
        assertEquals(2L, o.getSessionCount());
        assertEquals(20L, o.getCapacity());
        assertEquals(11L, o.getBookedPeople());
        assertEquals(55.0, o.getOccupancyPercent().doubleValue(), 0.001);
    }

    @Test
    void findTop5Categories_countsNonCancelledReservations() {
        List<TopItem> top = reservations.findTop5Categories(from(), to());

        assertEquals(1, top.size());
        assertEquals("Planinarenje", top.get(0).getName());
        assertEquals(3L, top.get(0).getTotal());
    }
    @Test
    void searchAdmin_filtersByCreatedDate() {
        LocalDate date = upcomingRes.getCreatedAt().toLocalDate();

        Page<Reservation> result = reservations.searchAdmin(
                null, null, null, "", date, PAGE
        );

        assertTrue(result.getTotalElements() > 0);

        assertTrue(result.getContent().stream()
                .allMatch(r -> r.getCreatedAt().toLocalDate().equals(date)));
    }
    @Test
    void findAll_returnsReservationsWithPagination() {
        Page<Reservation> result = reservations.findAll(PAGE);

        assertEquals(4, result.getTotalElements());
        assertEquals(4, result.getContent().size());
        assertTrue(result.getContent().stream()
                .allMatch(r -> r.getTripSession() != null));
    }

    @Test
    void getCancelPreview_countsOnlyConfirmedReservationsOfFutureActiveSessions() {
        // u RepositoryTestBase već postoje:
        // - upcoming (budući aktivni): upcomingRes (7 osoba, CONFIRMED) i cancelledRes (2 osobe, CANCELLED)
        // - inProgress (već počeo): 1 osoba, CONFIRMED
        // - past (prošli): 4 osobe, CONFIRMED

        // dodajmo i budući NEAKTIVAN termin s potvrđenom rezervacijom (ne smije ući u zbroj)
        var inactiveFuture = session(trip, now.plusDays(6));
        inactiveFuture.setActive(false);
        tripSessions.saveAndFlush(inactiveFuture);
        reservation(customer, inactiveFuture, 5, ReservationStatus.CONFIRMED, "250.00");

        // dodajmo i još jedan budući AKTIVAN termin s potvrđenom rezervacijom za 3 osobe
        var secondFuture = session(trip, now.plusDays(8));
        reservation(customer, secondFuture, 3, ReservationStatus.CONFIRMED, "150.00");
        reservations.flush();

        CancelPreview preview = reservations.getCancelPreview(trip.getId(), null, now);

        assertEquals(2L, preview.getSessions());
        assertEquals(2L, preview.getReservations());
        assertEquals(10L, preview.getPersons());
    }

    @Test
    void getCancelPreview_forSingleSessionExcludesPastAndInactive() {
        CancelPreview futurePreview = reservations.getCancelPreview(trip.getId(), upcoming.getId(), now);
        assertEquals(1L, futurePreview.getSessions());
        assertEquals(1L, futurePreview.getReservations());
        assertEquals(7L, futurePreview.getPersons());

        CancelPreview pastPreview = reservations.getCancelPreview(trip.getId(), past.getId(), now);
        assertEquals(0L, pastPreview.getSessions());
        assertEquals(0L, pastPreview.getReservations());
        assertEquals(0L, pastPreview.getPersons());
    }
}
