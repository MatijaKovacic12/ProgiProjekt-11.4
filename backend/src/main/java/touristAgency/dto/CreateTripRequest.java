package touristAgency.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateTripRequest {
    private String name;
    private String title;

    private String description;

    private Long categoryId;
    private String activityCategory;

    @Min(value = 1, message = "Duration must be at least 1 minute")
    private Integer durationMinutes;
    private String duration;

    @NotNull(message = "Price is required")
    @DecimalMin(value = "0.0", inclusive = true, message = "Price cannot be negative")
    private BigDecimal price;

    @NotNull(message = "Max participants is required")
    @Min(value = 1, message = "Max participants must be at least 1")
    private Integer maxParticipants;

    @Min(value = 0, message = "Required guides cannot be negative")
    private Integer requiredGuides;
    private Integer requiredGuideCount;

    private String location;
    private String locationName;
    private String departurePoint;

    /** Koordinate glavne lokacije (i mjesta polaska). Obavezne ako je zadana lokacija ili mjesto polaska. */
    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
    private BigDecimal latitude;

    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
    private BigDecimal longitude;

    /** Zastarjeli oblik "lat, lon" (tekst); koristi se samo ako latitude/longitude nisu zadani. */
    private String poiCoordinates;

    @Builder.Default
    private List<Long> additionalServiceIds = new ArrayList<>();

    @Builder.Default
    private List<String> additionalServices = new ArrayList<>();

    @Builder.Default
    private List<OffsetDateTime> scheduledTimeSlots = new ArrayList<>();

    @Builder.Default
    private List<@Valid LandmarkRequest> landmarks = new ArrayList<>();

    // Pomoćne metode koje ujednačavaju polja (jer frontend ponekad pošalje 'title', a ponekad 'name')
    public String resolveName() {
        if (name != null && !name.isBlank()) return name;
        if (title != null && !title.isBlank()) return title;
        return null;
    }

    public Integer resolveRequiredGuides() {
        if (requiredGuides != null) return requiredGuides;
        if (requiredGuideCount != null) return requiredGuideCount;
        return 1;
    }

    public String resolveLocationName() {
        if (locationName != null && !locationName.isBlank()) return locationName;
        if (location != null && !location.isBlank()) return location;
        return null;
    }
}