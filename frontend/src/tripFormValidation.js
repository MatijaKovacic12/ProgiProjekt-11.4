// Provjera forme izleta na klijentu (isti rasponi kao na backendu) i pretvorba u zahtjev.

// "45,81" i "45.81" su oba valjana; vraća broj ili null ako nije broj
export function parseCoordinate(value) {
  const text = String(value ?? '').trim().replace(',', '.');
  if (!/^-?\d+(\.\d+)?$/.test(text)) return null;
  return Number(text);
}

// Poruka o pogrešci za jednu koordinatu ili '' ako je valjana.
export function coordinateError(value, kind, label) {
  const limit = kind === 'lat' ? 90 : 180;
  const name = label || (kind === 'lat' ? 'Latitude' : 'Longitude');
  const number = parseCoordinate(value);
  if (String(value ?? '').trim() === '') return `${name} is required.`;
  if (number === null) return `${name} must be a number.`;
  if (Math.abs(number) > limit) return `${name} must be between -${limit} and ${limit}.`;
  return '';
}

export const EMPTY_LANDMARK = { name: '', description: '', significance: '', latitude: '', longitude: '' };

// Vraća prvu pogrešku forme (tekst) ili '' ako je sve u redu.
export function validateTripForm(form) {
  if (!form.title.trim()) return 'Please enter a tour title.';
  if (!form.description.trim()) return 'Please enter a description.';
  if (!form.categoryId) return 'Please select an activity category.';
  if (!String(form.duration).trim()) return 'Please enter the duration.';
  if (!form.location.trim()) return 'Please enter the main location.';
  if (!form.departurePoint.trim()) return 'Please enter the departure point.';
  if (Number(form.price) < 0 || String(form.price).trim() === '') return 'Please enter a valid price.';
  if (!(Number(form.maxParticipants) >= 1)) return 'Max capacity must be at least 1.';
  if (!(Number(form.requiredGuideCount) >= 1)) return 'At least 1 guide is required.';

  const latError = coordinateError(form.latitude, 'lat', 'Latitude');
  if (latError) return latError;
  const lonError = coordinateError(form.longitude, 'lon', 'Longitude');
  if (lonError) return lonError;

  for (let i = 0; i < form.landmarks.length; i += 1) {
    const lm = form.landmarks[i];
    const label = `Landmark ${i + 1}`;
    if (!lm.name.trim()) return `${label}: name is required.`;
    if (!lm.description.trim()) return `${label}: description is required.`;
    const e1 = coordinateError(lm.latitude, 'lat', `${label}: latitude`);
    if (e1) return e1;
    const e2 = coordinateError(lm.longitude, 'lon', `${label}: longitude`);
    if (e2) return e2;
  }
  return '';
}

export function landmarksToPayload(landmarks) {
  return landmarks.map((lm) => ({
    name: lm.name.trim(),
    description: lm.description.trim(),
    significance: lm.significance.trim() || null,
    latitude: parseCoordinate(lm.latitude),
    longitude: parseCoordinate(lm.longitude),
  }));
}

// LocationResponse s backenda -> stavka forme (sve kao tekst)
export function landmarksFromDetails(landmarks) {
  return (landmarks || []).map((lm) => ({
    name: lm.name || '',
    description: lm.description || '',
    significance: lm.significance || '',
    latitude: lm.latitude != null ? String(lm.latitude) : '',
    longitude: lm.longitude != null ? String(lm.longitude) : '',
  }));
}
