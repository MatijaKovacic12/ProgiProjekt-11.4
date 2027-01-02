package touristAgency.dto;

import touristAgency.repositories.projection.CancelPreview;

public record CancelPreviewResponse(
        long sessions,
        long reservations,
        long persons) {

    public static CancelPreviewResponse from(CancelPreview preview) {
        if (preview == null) {
            return new CancelPreviewResponse(0, 0, 0);
        }
        return new CancelPreviewResponse(
                preview.getSessions() != null ? preview.getSessions() : 0L,
                preview.getReservations() != null ? preview.getReservations() : 0L,
                preview.getPersons() != null ? preview.getPersons() : 0L
        );
    }
}