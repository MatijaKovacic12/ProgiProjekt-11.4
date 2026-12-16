import { useState, useEffect } from 'react';
import { getCategories, getAdditionalServices } from '../api/catalogClient.js';
import AdminReservations from '../components/AdminReservations.jsx';
import AdminTourSessions from '../components/AdminTourSessions.jsx';
import { countAffectedByTripDeletion } from '../api/reservationClient.js';
import { getTripsPage, getTripById, createTrip, updateTrip, deleteTrip } from '../api/tripClient.js';

const PAGE_SIZE = 10;

function AdminManagementPage() {
const [toursList, setToursList] = useState([]);
const [loadingTours, setLoadingTours] = useState(true);
const [toursError, setToursError] = useState(null);
const [page, setPage] = useState(0);
const [totalPages, setTotalPages] = useState(0);
const [reloadKey, setReloadKey] = useState(0);
const [categories, setCategories] = useState([]);
const [availableAddons, setAvailableAddons] = useState([]);
const [catalogError, setCatalogError] = useState(null);

  useEffect(() => {
    let isMounted = true;

    Promise.all([getCategories(), getAdditionalServices()])
        .then(([categoryData, addonData]) => {
          if (isMounted) {
            setCategories(categoryData);
            setAvailableAddons(addonData);
            setCatalogError(null);
          }
        })
        .catch((err) => {
          if (isMounted) {
            setCatalogError(err.message);
          }
        });

    return () => {
      isMounted = false;
    };
  }, []);


  useEffect(() => {
    let isMounted = true;

    getTripsPage(page, PAGE_SIZE)
        .then((data) => {
          if (isMounted) {
            setToursList(data.content);
            setTotalPages(data.totalPages);
            setToursError(null);
          }
        })
        .catch((err) => {
          if (isMounted) {
            setToursError(err.message);
          }
        })
        .finally(() => {
          if (isMounted) {
            setLoadingTours(false);
          }
        });

    return () => {
      isMounted = false;
    };
  }, [page, reloadKey]);

  const goToPage = (newPage) => {
    setLoadingTours(true);
    setPage(newPage);
  };

  const reloadTours = () => {
    setLoadingTours(true);
    setReloadKey((k) => k + 1);
  };

  const [isModalOpen, setIsModalOpen] = useState(false);
  const [sessionsTour, setSessionsTour] = useState(null);
  const [editingTourId, setEditingTourId] = useState(null);
  const [formError, setFormError] = useState('');
  const [formData, setFormData] = useState({
    title: '',
    description: '',
    categoryId: '',
    duration: '',
    departurePoint: '',
    price: '',
    maxParticipants: '',
    requiredGuideCount: 1,
    latitude: '',
    longitude: '',
    scheduledTimeSlots: [],
    additionalServiceIds: [],
    landmarks: [],
  });

  const [slotPicker, setSlotPicker] = useState({
    year: '2026',
    month: '11',
    day: '15',
    hour: '10',
    minute: '00',
  });

  const handleOpenAddModal = () => {
    setFormError('');
    setEditingTourId(null);
    setFormData({
      title: '',
      description: '',
      categoryId: categories.length > 0 ? String(categories[0].id) : '',
      duration: '3 hours',
      departurePoint: 'Main Square, Zagreb',
      price: 35,
      maxParticipants: 15,
      requiredGuideCount: 1,
      latitude: '45.8131',
      longitude: '15.9775',
      scheduledTimeSlots: ['2026-11-20 10:00', '2026-11-27 10:00'],
      additionalServiceIds: [],
      landmarks: [],
    });
    setSlotPicker({
      year: '2026',
      month: '11',
      day: '15',
      hour: '10',
      minute: '00',
    });
    setIsModalOpen(true);
  };

  const handleOpenEditModal = async (tour) => {
    setFormError('');
    try {
      const details = await getTripById(tour.id);
      const existingSlots = Array.isArray(details.scheduledTimeSlots)
        ? details.scheduledTimeSlots.map((s) => s.replace('T', ' ').slice(0, 16))
        : [];

      setEditingTourId(details.id);
      setFormData({
        title: details.title || '',
        description: details.description || '',
        categoryId: details.categoryId != null ? String(details.categoryId) : '',
        duration: details.duration || '',
        departurePoint: details.departurePoint || '',
        price: details.price ?? 0,
        maxParticipants: details.maxParticipants ?? 10,
        requiredGuideCount: details.requiredGuideCount || 1,
        latitude: details.latitude != null ? String(details.latitude) : '',
        longitude: details.longitude != null ? String(details.longitude) : '',
        scheduledTimeSlots: existingSlots,
        additionalServiceIds: (details.additionalServices || []).map((s) => s.id),
        landmarks: (details.landmarks || []).map((lm) => ({
          name: lm.name || '',
          description: lm.description || '',
          significance: lm.significance || '',
          latitude: lm.latitude != null ? String(lm.latitude) : '',
          longitude: lm.longitude != null ? String(lm.longitude) : '',
        })),
      });
      setSlotPicker({
        year: '2026',
        month: '11',
        day: '15',
        hour: '10',
        minute: '00',
      });
      setIsModalOpen(true);
    } catch (err) {
      alert(`Greška pri dohvaćanju detalja izleta: ${err.message}`);
    }
  };

  const handleCloseModal = () => {
    setIsModalOpen(false);
    setEditingTourId(null);
    setFormError('');
  };

  const handleAddSlot = (e) => {
    e.preventDefault();
    const formattedSlot = `${slotPicker.year}-${slotPicker.month}-${slotPicker.day} ${slotPicker.hour}:${slotPicker.minute}`;
    if (!formData.scheduledTimeSlots.includes(formattedSlot)) {
      setFormData((prev) => ({
        ...prev,
        scheduledTimeSlots: [...prev.scheduledTimeSlots, formattedSlot],
      }));
    }
  };

  const handleRemoveSlot = (slotToRemove) => {
    setFormData((prev) => ({
      ...prev,
      scheduledTimeSlots: prev.scheduledTimeSlots.filter((s) => s !== slotToRemove),
    }));
  };

  const handleToggleAddon = (addonId) => {
    setFormData((prev) => {
      const exists = prev.additionalServiceIds.includes(addonId);
      return {
        ...prev,
        additionalServiceIds: exists
          ? prev.additionalServiceIds.filter((id) => id !== addonId)
          : [...prev.additionalServiceIds, addonId],
      };
    });
  };

  const handleAddLandmark = () => {
    setFormData((prev) => ({
      ...prev,
      landmarks: [
        ...prev.landmarks,
        { name: '', description: '', significance: '', latitude: '', longitude: '' },
      ],
    }));
  };

  const handleLandmarkChange = (index, field, value) => {
    setFormData((prev) => ({
      ...prev,
      landmarks: prev.landmarks.map((lm, i) =>
        i === index ? { ...lm, [field]: value } : lm,
      ),
    }));
  };

  const handleRemoveLandmark = (index) => {
    setFormData((prev) => ({
      ...prev,
      landmarks: prev.landmarks.filter((_, i) => i !== index),
    }));
  };

  const validateCoordinates = (latStr, lonStr, label) => {
    if (String(latStr).trim() === '' || String(lonStr).trim() === '') {
      return `${label}: geografska širina i dužina su obavezne.`;
    }
    const lat = Number(latStr);
    const lon = Number(lonStr);
    if (Number.isNaN(lat) || lat < -90 || lat > 90) {
      return `${label}: latitude mora biti broj između -90 i 90.`;
    }
    if (Number.isNaN(lon) || lon < -180 || lon > 180) {
      return `${label}: longitude mora biti broj između -180 i 180.`;
    }
    return null;
  };

  const handleSaveTour = async (e) => {
    e.preventDefault();
    setFormError('');

    if (!formData.title.trim()) {
      setFormError('Naziv izleta je obavezan.');
      return;
    }
    if (!formData.categoryId) {
      setFormError('Odaberite kategoriju izleta.');
      return;
    }

    const mainCoordError = validateCoordinates(formData.latitude, formData.longitude, 'Koordinate izleta');
    if (mainCoordError) {
      setFormError(mainCoordError);
      return;
    }

    for (let i = 0; i < formData.landmarks.length; i += 1) {
      const lm = formData.landmarks[i];
      if (!lm.name.trim() || !lm.description.trim()) {
        setFormError(`Znamenitost #${i + 1}: naziv i opis su obavezni.`);
        return;
      }
      const lmCoordError = validateCoordinates(lm.latitude, lm.longitude, `Znamenitost #${i + 1}`);
      if (lmCoordError) {
        setFormError(lmCoordError);
        return;
      }
    }

    const formattedSlots = formData.scheduledTimeSlots
      .map((slot) => {
        try {
          const d = new Date(slot.replace(' ', 'T'));
          return !isNaN(d.getTime()) ? d.toISOString() : null;
        } catch {
          return null;
        }
      })
      .filter(Boolean);

    const payload = {
      title: formData.title.trim(),
      name: formData.title.trim(),
      description: formData.description.trim(),
      categoryId: Number(formData.categoryId),
      duration: formData.duration,
      location: formData.departurePoint ? formData.departurePoint.split(',')[0].trim() : 'Zagreb',
      departurePoint: formData.departurePoint.trim(),
      price: Number(formData.price) || 0,
      maxParticipants: Number(formData.maxParticipants) || 1,
      requiredGuideCount: Number(formData.requiredGuideCount) || 1,
      requiredGuides: Number(formData.requiredGuideCount) || 1,
      latitude: Number(formData.latitude),
      longitude: Number(formData.longitude),
      scheduledTimeSlots: formattedSlots,
      additionalServiceIds: formData.additionalServiceIds,
      landmarks: formData.landmarks.map((lm) => ({
        name: lm.name.trim(),
        description: lm.description.trim(),
        significance: lm.significance.trim(),
        latitude: Number(lm.latitude),
        longitude: Number(lm.longitude),
      })),
    };

    try {
      if (editingTourId) {
        await updateTrip(editingTourId, payload);
      } else {
        await createTrip(payload);
      }
      reloadTours();
      handleCloseModal();
    } catch (err) {
      setFormError(err.message);
    }
  };

  const handleDeleteTour = async (tourId) => {
    // upozorenje: brisanje izleta otkazuje potvrđene rezervacije svih njegovih budućih termina
    let affected = null;
    try {
      affected = await countAffectedByTripDeletion(tourId);
    } catch {
      affected = null;
    }

    const warning =
      affected === null
        ? 'Potvrđene rezervacije budućih termina bit će otkazane, a korisnici će dobiti e-mail.'
        : affected === 0
          ? 'Nema potvrđenih rezervacija koje bi bile pogođene.'
          : `Broj potvrđenih rezervacija koje će biti otkazane: ${affected}. Korisnici će dobiti e-mail.`;

    if (!window.confirm(`Are you sure you want to delete this tour?\n\n${warning}`)) {
      return;
    }

    try {
      await deleteTrip(tourId);

      if (toursList.length === 1 && page > 0) {
        goToPage(page - 1);
      } else {
        reloadTours();
      }
    } catch (err) {
      alert(`Greška pri brisanju izleta: ${err.message}`);
    }
  };


  return (
    <div className="page-container">
      <div style={{ marginBottom: '1.75rem' }}>
        <h2 style={{ margin: '0 0 0.4rem 0', fontSize: '1.75rem', color: '#111827' }}>
          Administrator Dashboard
        </h2>
      </div>

      <section style={{ marginBottom: '2.5rem' }}>
        <div className="section-header-row">
          <div>
            <h3 style={{ margin: '0 0 0.25rem 0', fontSize: '1.25rem', color: '#1f2937' }}>
              Tour Management
            </h3>
          </div>
          <button
            type="button"
            className="btn btn-primary"
            onClick={handleOpenAddModal}
          >
            + Add New Tour
          </button>
        </div>

        <div className="data-table-container">
          <table className="data-table">
            <thead>
              <tr>
                <th>Title</th>
                <th>Category</th>
                <th>Price</th>
                <th>Max Capacity</th>
                <th>Required Guides</th>
                <th>POI Coordinates</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody style={{ opacity: loadingTours ? 0.5 : 1 }}> {loadingTours && toursList.length === 0 && (
                <tr>
                  <td colSpan="7" style={{ textAlign: 'center', padding: '1.5rem', color: '#6b7280' }}>
                    Loading tours from backend...
                  </td>
                </tr>
            )}
            {toursError && !loadingTours && (
                <tr>
                  <td colSpan="7" style={{ textAlign: 'center', padding: '1.5rem', color: '#b91c1c' }}>
                    Error loading tours: {toursError}
                  </td>
                </tr>
            )}
            {!loadingTours && !toursError && toursList.length === 0 && (
                <tr>
                  <td colSpan="7" style={{ textAlign: 'center', padding: '1.5rem', color: '#6b7280' }}>
                    No tours found in database. Click &quot;Add New Tour&quot; to create one!
                  </td>
                </tr>
            )}
              {!toursError && toursList.map((tour) => (
                <tr key={tour.id}>
                  <td style={{ fontWeight: 600 }}>{tour.title}</td>
                  <td>
                    <span className="badge badge-info">{tour.activityCategory}</span>
                  </td>
                  <td>€{tour.price}</td>
                  <td>{tour.maxParticipants} participants</td>
                  <td>{tour.requiredGuideCount || 1} guide(s)</td>
                  <td>
                    {tour.latitude != null && tour.longitude != null ? (
                      <code style={{ fontSize: '0.8rem', color: '#0369a1' }}>
                        {tour.latitude}, {tour.longitude}
                      </code>
                    ) : (
                      <span style={{ color: '#94a3b8', fontSize: '0.8rem' }}>Not set</span>
                    )}
                  </td>
                  <td style={{ textAlign: 'right' }}>
                    <div className="btn-group" style={{ justifyContent: 'flex-end' }}>
                      <button
                        type="button"
                        className="btn btn-sm btn-secondary"
                        onClick={() => handleOpenEditModal(tour)}
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        className="btn btn-sm btn-secondary"
                        onClick={() => setSessionsTour(tour)}
                      >
                        Sessions
                      </button>
                      <button
                        type="button"
                        className="btn btn-sm btn-secondary"
                        style={{ color: '#b91c1c' }}
                        onClick={() => handleDeleteTour(tour.id)}
                        title="Delete tour"
                      >
                        Delete
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {totalPages > 1 && (
          <div
            style={{
              display: 'flex',
              justifyContent: 'center',
              alignItems: 'center',
              gap: '0.75rem',
              marginTop: '0.75rem',
            }}
          >
            <button
              type="button"
              className="btn btn-sm btn-secondary"
              onClick={() => goToPage(page - 1)}
              disabled={page === 0 || loadingTours}
            >
              ← Previous
            </button>
            <span style={{ fontSize: '0.85rem', color: '#475569' }}>
              Page {page + 1} of {totalPages}
            </span>
            <button
              type="button"
              className="btn btn-sm btn-secondary"
              onClick={() => goToPage(page + 1)}
              disabled={page + 1 >= totalPages || loadingTours}
            >
              Next →
            </button>
          </div>
        )}
      </section>

      <AdminReservations />

      {sessionsTour && (
        <AdminTourSessions
          tour={sessionsTour}
          onClose={() => setSessionsTour(null)}
          onChanged={reloadTours}
        />
      )}

      {isModalOpen && (
        <div className="modal-backdrop" onClick={handleCloseModal}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3 style={{ margin: 0, fontSize: '1.25rem', color: '#111827' }}>
                {editingTourId ? 'Edit Tour Specification' : 'Add New Tour'}
              </h3>
              <button
                type="button"
                className="btn btn-sm btn-secondary"
                onClick={handleCloseModal}
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleSaveTour}>
              <div className="modal-body">
                  {formError && <div className="error-banner">{formError}</div>}
                <div>
                  <label className="form-label" htmlFor="field-tour-title">
                    Tour Title *
                  </label>
                  <input
                    id="field-tour-title"
                    type="text"
                    className="form-input"
                    value={formData.title}
                    onChange={(e) => setFormData({ ...formData, title: e.target.value })}
                    placeholder="e.g. Istrian Truffle Hunting Excursion"
                    required
                  />
                </div>

                <div>
                  <label className="form-label" htmlFor="field-tour-description">
                    Description *
                  </label>
                  <textarea
                    id="field-tour-description"
                    className="form-input"
                    rows="3"
                    value={formData.description}
                    onChange={(e) => setFormData({ ...formData, description: e.target.value })}
                    placeholder="Provide a detailed description of the tour route, highlights, and experience..."
                    required
                  />
                </div>

                <div className="form-grid-2">
                  <div>
                    <label className="form-label" htmlFor="field-tour-category">
                      Activity Category *
                    </label>
                    <select
                      id="field-tour-category"
                      className="form-select"
                      value={formData.categoryId}
                      onChange={(e) => setFormData({ ...formData, categoryId: e.target.value })}
                    >
                      <option value="" disabled>
                        Select a category
                      </option>
                      {categories.map((category) => (
                        <option key={category.id} value={String(category.id)}>
                          {category.name}
                        </option>
                      ))}
                    </select>
                    {catalogError && (
                      <p style={{ color: '#b91c1c', fontSize: '0.8rem', marginTop: '0.25rem' }}>
                        Error loading categories and services: {catalogError}
                      </p>
                    )}
                  </div>

                  <div>
                    <label className="form-label" htmlFor="field-tour-duration">
                      Duration *
                    </label>
                    <input
                      id="field-tour-duration"
                      type="text"
                      className="form-input"
                      value={formData.duration}
                      onChange={(e) => setFormData({ ...formData, duration: e.target.value })}
                      placeholder="e.g. 3.5 hours"
                      required
                    />
                  </div>
                </div>

                <div>
                  <label className="form-label" htmlFor="field-tour-departure">
                    Departure Point *
                  </label>
                  <input
                    id="field-tour-departure"
                    type="text"
                    className="form-input"
                    value={formData.departurePoint}
                    onChange={(e) => setFormData({ ...formData, departurePoint: e.target.value })}
                    placeholder="e.g. Ban Jelačić Square, Zagreb"
                    required
                  />
                </div>

                <div className="form-grid-2">
                  <div>
                    <label className="form-label" htmlFor="field-tour-price">
                      Base Price per Person (€) *
                    </label>
                    <input
                      id="field-tour-price"
                      type="number"
                      className="form-input"
                      min="0"
                      step="1"
                      value={formData.price}
                      onChange={(e) => setFormData({ ...formData, price: e.target.value })}
                      placeholder="e.g. 45"
                      required
                    />
                  </div>

                  <div>
                    <label className="form-label" htmlFor="field-tour-capacity">
                      Max Capacity (Participants) *
                    </label>
                    <input
                      id="field-tour-capacity"
                      type="number"
                      className="form-input"
                      min="1"
                      value={formData.maxParticipants}
                      onChange={(e) => setFormData({ ...formData, maxParticipants: e.target.value })}
                      placeholder="e.g. 15"
                      required
                    />
                  </div>
                </div>

                <div>
                  <label className="form-label" htmlFor="field-tour-guides">
                    Required Guides *
                  </label>
                  <input
                    id="field-tour-guides"
                    type="number"
                    className="form-input"
                    min="1"
                    value={formData.requiredGuideCount}
                    onChange={(e) => setFormData({ ...formData, requiredGuideCount: e.target.value })}
                    placeholder="e.g. 1"
                    required
                  />
                </div>

                <div className="form-grid-2">
                  <div>
                    <label className="form-label" htmlFor="field-tour-lat">
                      Latitude (-90 do 90) *
                    </label>
                    <input
                      id="field-tour-lat"
                      type="number"
                      step="any"
                      className="form-input"
                      value={formData.latitude}
                      onChange={(e) => setFormData({ ...formData, latitude: e.target.value })}
                      placeholder="e.g. 45.8131"
                      required
                    />
                  </div>

                  <div>
                    <label className="form-label" htmlFor="field-tour-lon">
                      Longitude (-180 do 180) *
                    </label>
                    <input
                      id="field-tour-lon"
                      type="number"
                      step="any"
                      className="form-input"
                      value={formData.longitude}
                      onChange={(e) => setFormData({ ...formData, longitude: e.target.value })}
                      placeholder="e.g. 15.9775"
                      required
                    />
                  </div>
                </div>

                <div>
                  <label className="form-label">
                    Scheduled Time Slots *
                  </label>
                  <div
                    style={{
                      display: 'flex',
                      gap: '0.4rem',
                      flexWrap: 'wrap',
                      alignItems: 'center',
                      marginBottom: '0.6rem',
                    }}
                  >
                    <select
                      className="form-select"
                      style={{ width: 'auto' }}
                      value={slotPicker.year}
                      onChange={(e) => setSlotPicker({ ...slotPicker, year: e.target.value })}
                      aria-label="Select Year"
                    >
                      <option value="2026">2026</option>
                      <option value="2027">2027</option>
                      <option value="2028">2028</option>
                    </select>

                    <select
                      className="form-select"
                      style={{ width: 'auto' }}
                      value={slotPicker.month}
                      onChange={(e) => setSlotPicker({ ...slotPicker, month: e.target.value })}
                      aria-label="Select Month"
                    >
                      <option value="01">01 - Jan</option>
                      <option value="02">02 - Feb</option>
                      <option value="03">03 - Mar</option>
                      <option value="04">04 - Apr</option>
                      <option value="05">05 - May</option>
                      <option value="06">06 - Jun</option>
                      <option value="07">07 - Jul</option>
                      <option value="08">08 - Aug</option>
                      <option value="09">09 - Sep</option>
                      <option value="10">10 - Oct</option>
                      <option value="11">11 - Nov</option>
                      <option value="12">12 - Dec</option>
                    </select>

                    <select
                      className="form-select"
                      style={{ width: 'auto' }}
                      value={slotPicker.day}
                      onChange={(e) => setSlotPicker({ ...slotPicker, day: e.target.value })}
                      aria-label="Select Day"
                    >
                      {Array.from({ length: 31 }, (_, i) => String(i + 1).padStart(2, '0')).map((d) => (
                        <option key={d} value={d}>
                          {d}
                        </option>
                      ))}
                    </select>

                    <span style={{ fontWeight: 600, color: '#64748b', fontSize: '0.85rem' }}>at</span>

                    <select
                      className="form-select"
                      style={{ width: 'auto' }}
                      value={slotPicker.hour}
                      onChange={(e) => setSlotPicker({ ...slotPicker, hour: e.target.value })}
                      aria-label="Select Hour"
                    >
                      {Array.from({ length: 24 }, (_, i) => String(i).padStart(2, '0')).map((h) => (
                        <option key={h} value={h}>
                          {h}:00
                        </option>
                      ))}
                    </select>

                    <select
                      className="form-select"
                      style={{ width: 'auto' }}
                      value={slotPicker.minute}
                      onChange={(e) => setSlotPicker({ ...slotPicker, minute: e.target.value })}
                      aria-label="Select Minute"
                    >
                      <option value="00">00</option>
                      <option value="15">15</option>
                      <option value="30">30</option>
                      <option value="45">45</option>
                    </select>

                    <button
                      type="button"
                      className="btn btn-sm btn-secondary"
                      onClick={handleAddSlot}
                      style={{ whiteSpace: 'nowrap' }}
                    >
                      + Add Slot
                    </button>
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      gap: '0.4rem',
                      minHeight: '36px',
                      padding: '0.5rem',
                      backgroundColor: '#f8fafc',
                      border: '1px solid #e2e8f0',
                      borderRadius: '6px',
                    }}
                  >
                    {formData.scheduledTimeSlots.length > 0 ? (
                      formData.scheduledTimeSlots.map((slot) => (
                        <span
                          key={slot}
                          className="badge badge-info"
                          style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '0.4rem',
                            fontSize: '0.8rem',
                            padding: '0.25rem 0.6rem',
                          }}
                        >
                          <span>{slot}</span>
                          <button
                            type="button"
                            onClick={() => handleRemoveSlot(slot)}
                            style={{
                              background: 'none',
                              border: 'none',
                              color: '#0369a1',
                              cursor: 'pointer',
                              padding: 0,
                              fontWeight: 'bold',
                              fontSize: '0.85rem',
                              lineHeight: 1,
                            }}
                            title="Remove slot"
                          >
                            ×
                          </button>
                        </span>
                      ))
                    ) : (
                      <span style={{ fontSize: '0.8rem', color: '#94a3b8', fontStyle: 'italic' }}>
                        No time slots added yet. Select date &amp; time above and click &quot;+ Add Slot&quot;.
                      </span>
                    )}
                  </div>
                </div>

                <div>
                  <label className="form-label">
                    Add-on Services (Optional extras available for this tour)
                  </label>
                  <div className="form-checkbox-group">
                    {availableAddons.map((addon) => (
                      <label
                        key={addon.id}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '0.4rem',
                          fontSize: '0.85rem',
                          color: '#374151',
                          cursor: 'pointer',
                        }}
                      >
                        <input
                          type="checkbox"
                          checked={formData.additionalServiceIds.includes(addon.id)}
                          onChange={() => handleToggleAddon(addon.id)}
                        />
                        <span>{addon.name} (€{addon.price})</span>
                      </label>
                    ))}
                  </div>
                </div>
              <div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                  <label className="form-label" style={{ margin: 0 }}>
                    Znamenitosti
                  </label>
                  <button
                    type="button"
                    className="btn btn-sm btn-secondary"
                    onClick={handleAddLandmark}
                  >
                    + Dodaj
                  </button>
                </div>

                {formData.landmarks.length === 0 ? (
                  <p style={{ fontSize: '0.8rem', color: '#94a3b8', fontStyle: 'italic', margin: 0 }}>
                    Nema dodanih znamenitosti.
                  </p>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                    {formData.landmarks.map((lm, index) => (
                      <div
                        key={index}
                        style={{
                          padding: '0.75rem',
                          border: '1px solid #e2e8f0',
                          borderRadius: '6px',
                          backgroundColor: '#f8fafc',
                          display: 'flex',
                          flexDirection: 'column',
                          gap: '0.5rem',
                        }}
                      >
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                          <strong style={{ fontSize: '0.85rem', color: '#334155' }}>
                            Znamenitost #{index + 1}
                          </strong>
                          <button
                            type="button"
                            className="btn btn-sm btn-secondary"
                            style={{ color: '#b91c1c' }}
                            onClick={() => handleRemoveLandmark(index)}
                          >
                            Ukloni
                          </button>
                        </div>

                        <input
                          type="text"
                          className="form-input"
                          placeholder="Naziv *"
                          value={lm.name}
                          onChange={(e) => handleLandmarkChange(index, 'name', e.target.value)}
                          required
                        />
                        <input
                          type="text"
                          className="form-input"
                          placeholder="Opis *"
                          value={lm.description}
                          onChange={(e) => handleLandmarkChange(index, 'description', e.target.value)}
                          required
                        />
                        <input
                          type="text"
                          className="form-input"
                          placeholder="Značaj (opcionalno)"
                          value={lm.significance}
                          onChange={(e) => handleLandmarkChange(index, 'significance', e.target.value)}
                        />
                        <div className="form-grid-2">
                          <input
                            type="number"
                            step="any"
                            className="form-input"
                            placeholder="Latitude (-90 do 90) *"
                            value={lm.latitude}
                            onChange={(e) => handleLandmarkChange(index, 'latitude', e.target.value)}
                            required
                          />
                          <input
                            type="number"
                            step="any"
                            className="form-input"
                            placeholder="Longitude (-180 do 180) *"
                            value={lm.longitude}
                            onChange={(e) => handleLandmarkChange(index, 'longitude', e.target.value)}
                            required
                          />
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={handleCloseModal}
                >
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary">
                  {editingTourId ? 'Save Changes' : 'Create Tour'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

export default AdminManagementPage;
