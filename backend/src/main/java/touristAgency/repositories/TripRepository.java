package touristAgency.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import touristAgency.models.Trip;

import org.springframework.data.domain.Pageable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip,Long> {

    @EntityGraph(attributePaths = {"category", "additionalServices", "locations"})
    Optional<Trip> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = "category")
    List<Trip> findByActiveTrueOrderByNameAsc();

    @EntityGraph(attributePaths = "category")
    Page<Trip> findByActiveTrueOrderByNameAsc(Pageable pageable);

    /** Zajednički WHERE za upit i za count upit (mora biti isti da broj ukupnih rezultata odgovara stranicama). */
    String SEARCH_WHERE = """
            where t.active = true
              and (:categoryId  is null or t.category.id = :categoryId)
              and (:minDuration is null or t.durationMinutes >= :minDuration)
              and (:maxDuration is null or t.durationMinutes <= :maxDuration)
              and (:minPrice    is null or t.price           >= :minPrice)
              and (:maxPrice    is null or t.price           <= :maxPrice)
              and (:search = '' or lower(t.name) like lower(concat('%', :search, '%'))
                                or lower(t.description) like lower(concat('%', :search, '%'))
                                or exists (
                                    select ls from Location ls
                                    where ls.trip = t
                                      and lower(ls.name) like lower(concat('%', :search, '%'))))
              and (:location = '' or exists (
                      select l from Location l
                      where l.trip = t
                        and l.type = touristAgency.models.LocationType.MAIN
                        and lower(l.name) like lower(concat('%', :location, '%'))))
              and exists (
                      select s from TripSession s
                      where s.trip = t
                        and s.active = true
                        and s.startTime >  :now
                        and s.startTime >= :dateFrom
                        and s.startTime <  :dateTo
                        and t.maxParticipants - coalesce((
                                select sum(r.numberOfPeople) from Reservation r
                                where r.tripSession = s
                                  and r.status <> touristAgency.models.ReservationStatus.CANCELLED), 0)
                            >= :requiredSeats)
            """;

    /** Pretraga bez paginacije (svi rezultati); tekst pretrage se ne koristi, samo lokacija. */
    default List<Trip> search(OffsetDateTime now,
                              OffsetDateTime dateFrom,
                              OffsetDateTime dateTo,
                              String location,
                              Long categoryId,
                              Integer minDuration,
                              Integer maxDuration,
                              BigDecimal minPrice,
                              BigDecimal maxPrice,
                              int requiredSeats) {
        return searchPage(now, dateFrom, dateTo, null, location, categoryId,
                minDuration, maxDuration, minPrice, maxPrice, requiredSeats, Pageable.unpaged()).getContent();
    }

    /**
     * Stranica izleta koji zadovoljavaju SVE zadane kriterije i imaju budući termin s dovoljno slobodnih mjesta.
     * Sortiranje je fiksno (naziv pa id), da izleti s istim nazivom ne bi bili dupli ili preskočeni između stranica.
     */
    default Page<Trip> searchPage(OffsetDateTime now,
                                  OffsetDateTime dateFrom,
                                  OffsetDateTime dateTo,
                                  String search,
                                  String location,
                                  Long categoryId,
                                  Integer minDuration,
                                  Integer maxDuration,
                                  BigDecimal minPrice,
                                  BigDecimal maxPrice,
                                  int requiredSeats,
                                  Pageable pageable) {
        OffsetDateTime from = (dateFrom == null) ? now : dateFrom;
        OffsetDateTime to = (dateTo == null) ? now.plusYears(100) : dateTo;
        String text = (search == null) ? "" : search.trim();
        String loc = (location == null) ? "" : location.trim();

        return searchQuery(now, from, to, text, loc, categoryId,
                minDuration, maxDuration, minPrice, maxPrice, requiredSeats, pageable);
    }

    @EntityGraph(attributePaths = "category")
    @Query(value = "select t from Trip t " + SEARCH_WHERE + " order by t.name, t.id",
            countQuery = "select count(t) from Trip t " + SEARCH_WHERE)
    Page<Trip> searchQuery(@Param("now") OffsetDateTime now,
                           @Param("dateFrom") OffsetDateTime dateFrom,
                           @Param("dateTo") OffsetDateTime dateTo,
                           @Param("search") String search,
                           @Param("location") String location,
                           @Param("categoryId") Long categoryId,
                           @Param("minDuration") Integer minDuration,
                           @Param("maxDuration") Integer maxDuration,
                           @Param("minPrice") BigDecimal minPrice,
                           @Param("maxPrice") BigDecimal maxPrice,
                           @Param("requiredSeats") int requiredSeats,
                           Pageable pageable);

}
