package touristAgency.unitTests.mappers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import touristAgency.dto.AdminReservationResponse;
import touristAgency.dto.MyReservationResponse;
import touristAgency.mappers.ReservationMapper;
import touristAgency.models.AppUser;
import touristAgency.models.Reservation;
import touristAgency.models.ReservationStatus;
import touristAgency.models.Trip;
import touristAgency.models.TripSession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservationMapperTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T12:00:00+01:00");

    private Reservation buildReservation(ReservationStatus status, OffsetDateTime startTime) {
        AppUser customer = new AppUser();
        customer.setId(1L);
        customer.setFirstName("Ana");
        customer.setLastName("Horvat");
        customer.setEmail("ana@test.hr");

        Trip trip = new Trip();
        trip.setId(10L);
        trip.setName("Plitvice Tour");

        TripSession session = new TripSession();
        session.setId(20L);
        session.setTrip(trip);
        session.setStartTime(startTime);

        Reservation reservation = new Reservation();
        reservation.setId(30L);
        reservation.setCustomer(customer);
        reservation.setTripSession(session);
        reservation.setNumberOfPeople(2);
        reservation.setTotalPrice(new BigDecimal("100.00"));
        reservation.setStatus(status);
        reservation.setCreatedAt(NOW.minusDays(2));
        return reservation;
    }

    @Test
    @DisplayName("Potvrđena buduća rezervacija je cancellable=true")
    void confirmedFutureReservation_isCancellable() {
        Reservation reservation = buildReservation(ReservationStatus.CONFIRMED, NOW.plusHours(3));

        MyReservationResponse myResp = ReservationMapper.toMyResponse(reservation, NOW);
        AdminReservationResponse adminResp = ReservationMapper.toAdminResponse(reservation);

        assertTrue(myResp.cancellable());
        assertTrue(adminResp.cancellable());
    }

    @Test
    @DisplayName("Potvrđena prošla (ili upravo započeta) rezervacija ima cancellable=false za korisnika, a true za admina")
    void confirmedPastOrStartedReservation_isNotCancellableForUser() {
        Reservation past = buildReservation(ReservationStatus.CONFIRMED, NOW.minusHours(1));
        Reservation exactStart = buildReservation(ReservationStatus.CONFIRMED, NOW);

        assertFalse(ReservationMapper.toMyResponse(past, NOW).cancellable());
        assertFalse(ReservationMapper.toMyResponse(exactStart, NOW).cancellable());
        assertTrue(ReservationMapper.toAdminResponse(past).cancellable());
    }

    @Test
    @DisplayName("Otkazana rezervacija ima cancellable=false (čak i za budući termin)")
    void cancelledReservation_isNotCancellable() {
        Reservation cancelled = buildReservation(ReservationStatus.CANCELLED, NOW.plusDays(2));

        assertFalse(ReservationMapper.toMyResponse(cancelled, NOW).cancellable());
        assertFalse(ReservationMapper.toAdminResponse(cancelled).cancellable());
    }

    @Test
    @DisplayName("Realizirana (COMPLETED) rezervacija ima cancellable=false")
    void completedReservation_isNotCancellable() {
        Reservation completed = buildReservation(ReservationStatus.COMPLETED, NOW.minusDays(3));

        assertFalse(ReservationMapper.toMyResponse(completed, NOW).cancellable());
        assertFalse(ReservationMapper.toAdminResponse(completed).cancellable());
    }
}