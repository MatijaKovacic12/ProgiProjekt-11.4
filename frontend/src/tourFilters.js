// Stanje filtera pretrage izleta i njegovo mapiranje na kriterije backenda (GET /api/trips/paged).

export const EMPTY_FILTERS = {
  search: '',
  location: '',
  categoryId: '',
  dateFrom: '',   // yyyy-mm-dd (date picker)
  dateTo: '',     // yyyy-mm-dd, uključivo
  duration: '',   // '', 'short', 'medium', 'full'
  maxPrice: '',
  participants: '',
};

// Trajanje u minutama; vrijednosti odgovaraju oznakama u izborniku.
const DURATION_RANGES = {
  short: { maxDuration: 150 },                       // do 2,5 h
  medium: { minDuration: 180, maxDuration: 300 },    // 3 do 5 h
  full: { minDuration: 301 },                        // preko 5 h
};

// yyyy-mm-dd u ponoć po lokalnom vremenu, kao ISO instant koji backend razumije
function startOfLocalDay(dateString, plusDays = 0) {
  const [y, m, d] = dateString.split('-').map(Number);
  return new Date(y, m - 1, d + plusDays, 0, 0, 0, 0).toISOString();
}

export function validateFilters(filters) {
  if (filters.dateFrom && filters.dateTo && filters.dateFrom > filters.dateTo) {
    return 'The "from" date must not be after the "to" date.';
  }
  if (filters.maxPrice !== '' && Number(filters.maxPrice) < 0) {
    return 'Max price must not be negative.';
  }
  if (filters.participants !== '' && Number(filters.participants) < 1) {
    return 'Participants must be at least 1.';
  }
  return '';
}

// Kriteriji za backend. requiredSeats se šalje uvijek (min. 1), pa se prikazuju samo izleti
// koji imaju budući termin s dovoljno slobodnih mjesta.
export function buildTripCriteria(filters) {
  const criteria = {
    requiredSeats: Math.max(1, Number(filters.participants) || 1),
  };

  const search = filters.search.trim();
  if (search) criteria.search = search;
  if (filters.location) criteria.location = filters.location;
  if (filters.categoryId) criteria.categoryId = filters.categoryId;
  if (filters.maxPrice !== '') criteria.maxPrice = filters.maxPrice;
  if (filters.dateFrom) criteria.dateFrom = startOfLocalDay(filters.dateFrom);
  if (filters.dateTo) criteria.dateTo = startOfLocalDay(filters.dateTo, 1);

  Object.assign(criteria, DURATION_RANGES[filters.duration] || {});

  return criteria;
}
