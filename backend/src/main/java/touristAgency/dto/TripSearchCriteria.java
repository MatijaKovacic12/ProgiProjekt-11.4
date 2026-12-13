package touristAgency.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripSearchCriteria {
    private String search;
    private String location;
    private Long categoryId;
    private String category;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime dateFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime dateTo;

    private Integer minDuration;
    private Integer maxDuration;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;

    /** null = nije zadano (ne filtrira po slobodnim mjestima); zadana vrijednost u pretrazi je 1. */
    private Integer requiredSeats;

    /** Je li zadan ijedan kriterij (prazni tekstovi se ne računaju). */
    public boolean hasFilters() {
        return notBlank(search) || notBlank(location) || categoryId != null || notBlank(category)
                || dateFrom != null || dateTo != null
                || minDuration != null || maxDuration != null
                || minPrice != null || maxPrice != null
                || requiredSeats != null;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}