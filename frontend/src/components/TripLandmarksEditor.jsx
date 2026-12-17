import { EMPTY_LANDMARK } from '../tripFormValidation.js';

// Uređivanje popisa znamenitosti izleta: naziv, opis, značaj, latitude, longitude + Add/Remove.
function TripLandmarksEditor({ landmarks, onChange }) {
  const update = (index, key, value) => {
    onChange(landmarks.map((lm, i) => (i === index ? { ...lm, [key]: value } : lm)));
  };
  const add = () => onChange([...landmarks, { ...EMPTY_LANDMARK }]);
  const remove = (index) => onChange(landmarks.filter((_, i) => i !== index));

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
        <label className="form-label" style={{ margin: 0 }}>Landmarks (Optional)</label>
        <button type="button" className="btn btn-sm btn-secondary" onClick={add}>
          + Add Landmark
        </button>
      </div>

      {landmarks.length === 0 && (
        <p style={{ margin: 0, fontSize: '0.8rem', color: '#94a3b8', fontStyle: 'italic' }}>
          No landmarks added. Click &quot;+ Add Landmark&quot; to add one.
        </p>
      )}

      {landmarks.map((lm, index) => (
        <div
          key={index}
          style={{
            border: '1px solid #e2e8f0',
            borderRadius: '6px',
            padding: '0.75rem',
            marginBottom: '0.6rem',
            backgroundColor: '#f8fafc',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
            <strong style={{ fontSize: '0.85rem', color: '#374151' }}>Landmark {index + 1}</strong>
            <button type="button" className="btn btn-sm btn-secondary" style={{ color: '#b91c1c' }} onClick={() => remove(index)}>
              Remove
            </button>
          </div>

          <div className="form-grid-2">
            <div>
              <label className="form-label" htmlFor={`landmark-name-${index}`}>Name *</label>
              <input
                id={`landmark-name-${index}`}
                type="text"
                className="form-input"
                maxLength={200}
                value={lm.name}
                onChange={(e) => update(index, 'name', e.target.value)}
                placeholder="e.g. Stone Gate"
              />
            </div>
            <div>
              <label className="form-label" htmlFor={`landmark-significance-${index}`}>Significance</label>
              <input
                id={`landmark-significance-${index}`}
                type="text"
                className="form-input"
                maxLength={1000}
                value={lm.significance}
                onChange={(e) => update(index, 'significance', e.target.value)}
                placeholder="e.g. Medieval city gate"
              />
            </div>
          </div>

          <div style={{ marginTop: '0.5rem' }}>
            <label className="form-label" htmlFor={`landmark-description-${index}`}>Description *</label>
            <input
              id={`landmark-description-${index}`}
              type="text"
              className="form-input"
              maxLength={1000}
              value={lm.description}
              onChange={(e) => update(index, 'description', e.target.value)}
              placeholder="Short description"
            />
          </div>

          <div className="form-grid-2" style={{ marginTop: '0.5rem' }}>
            <div>
              <label className="form-label" htmlFor={`landmark-lat-${index}`}>Latitude *</label>
              <input
                id={`landmark-lat-${index}`}
                type="text"
                inputMode="decimal"
                className="form-input"
                value={lm.latitude}
                onChange={(e) => update(index, 'latitude', e.target.value)}
                placeholder="-90 to 90, e.g. 45.8131"
              />
            </div>
            <div>
              <label className="form-label" htmlFor={`landmark-lon-${index}`}>Longitude *</label>
              <input
                id={`landmark-lon-${index}`}
                type="text"
                inputMode="decimal"
                className="form-input"
                value={lm.longitude}
                onChange={(e) => update(index, 'longitude', e.target.value)}
                placeholder="-180 to 180, e.g. 15.9775"
              />
            </div>
          </div>
        </div>
      ))}
    </div>
  );
}

export default TripLandmarksEditor;
