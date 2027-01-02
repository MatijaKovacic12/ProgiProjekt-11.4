// { 'landmarks[0].latitude': 'Latitude must be ...' } -> "Landmark 1: Latitude must be ..."
function formatFieldErrors(fieldErrors) {
    if (!fieldErrors || typeof fieldErrors !== 'object') return '';
    return Object.entries(fieldErrors)
        .map(([field, msg]) => {
            const m = /^landmarks\[(\d+)\]/.exec(field);
            return m ? `Landmark ${Number(m[1]) + 1}: ${msg}` : msg;
        })
        .join('; ');
}

async function handleResponse(res) {
    if (!res.ok) {
        let message =
            res.status === 401
                ? 'Morate biti prijavljeni za ovu akciju.'
                : res.status === 403
                    ? 'Nemate administratorske ovlasti za ovu akciju.'
                    : `Request failed (${res.status})`;
        try {
            const body = await res.json();
            if (body?.fieldErrors && typeof body.fieldErrors === 'object') {
                const details = Object.values(body.fieldErrors).join(', ');
                message = details || body.message || message;
            } else if (body?.message) {
                message = body.message;
                const details = formatFieldErrors(body.fieldErrors);
                if (details) message = `${message} ${details}`;
            } else if (body?.errors && Array.isArray(body.errors)) {
                message = body.errors.join(', ');
            }
        } catch {

        }
        const error = new Error(message);
        error.status = res.status;
        throw error;
    }


    if (res.status === 204) {
        return null;
    }

    return res.json();
}

function buildCriteriaParams(criteria = {}) {
    const params = new URLSearchParams();

    Object.entries(criteria).forEach(([key, value]) => {
        if (value !== undefined && value !== null && value !== '') {
            params.append(key, value);
        }
    });

    return params;
}

export async function getTrips(criteria = {}) {
    const params = buildCriteriaParams(criteria);
    const query = params.toString() ? `?${params.toString()}` : '';
    const res = await fetch(`/api/trips${query}`);
    return handleResponse(res);
}


// criteria: search, location, categoryId, dateFrom, dateTo, minDuration, maxDuration, minPrice, maxPrice,
// requiredSeats (isti kao getTrips). Bez kriterija vraća sve aktivne izlete (admin).
export async function getTripsPage(page = 0, size = 15, criteria = {}) {
    const params = buildCriteriaParams(criteria);
    params.set('page', page);
    params.set('size', size);
    const res = await fetch(`/api/trips/paged?${params.toString()}`);
    return handleResponse(res);
}


export async function getTripById(id) {
    const res = await fetch(`/api/trips/${id}`);
    return handleResponse(res);
}


export async function createTrip(tripData) {
    const res = await fetch('/api/trips', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(tripData),
    });
    return handleResponse(res);
}

export async function updateTrip(id, tripData) {
    const res = await fetch(`/api/trips/${id}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(tripData),
    });
    return handleResponse(res);
}


export async function deleteTrip(id) {
    const res = await fetch(`/api/trips/${id}`, {
        method: 'DELETE',
    });
    return handleResponse(res);
}


export async function getTripSessions(tripId) {
    const res = await fetch(`/api/trips/${tripId}/sessions`);
    return handleResponse(res);
}


export async function addTripSession(tripId, sessionData) {
    const res = await fetch(`/api/trips/${tripId}/sessions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(sessionData),
    });
    return handleResponse(res);
}


export async function cancelTripSession(tripId, sessionId) {
    const res = await fetch(`/api/trips/${tripId}/sessions/${sessionId}`, {
        method: 'DELETE',
    });
    return handleResponse(res);
}

export async function getTripCancelPreview(tripId) {
    const res = await fetch(`/api/trips/${tripId}/cancel-preview`);
    return handleResponse(res);
}


export async function getSessionCancelPreview(tripId, sessionId) {
    const res = await fetch(`/api/trips/${tripId}/sessions/${sessionId}/cancel-preview`);
    return handleResponse(res);
}
