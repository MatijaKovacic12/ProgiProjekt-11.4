
import { useEffect, useState } from 'react'
import {
  MapContainer,
  TileLayer,
  Marker,
  useMap,
  useMapEvents,
} from 'react-leaflet'

function MapBounds({ locations }) {
  const map = useMap()

  useEffect(() => {
    if (locations.length === 0) {
      return
    }

    const bounds = locations.map((location) => [
      Number(location.latitude),
      Number(location.longitude),
    ])

    if (bounds.length === 1) {
      map.setView(bounds[0], 15)
    } else {
      map.fitBounds(bounds, {
        padding: [40, 40],
        maxZoom: 16,
      })
    }
  }, [locations, map])

  return null
}

function MapInteraction({ onMapClick }) {
  useMapEvents({
    click: () => onMapClick(),
  })

  return null
}

function LocationModal({ location, onClose }) {
  useEffect(() => {
    function handleKeyDown(event) {
      if (event.key === 'Escape') {
        onClose()
      }
    }

    window.addEventListener('keydown', handleKeyDown)

    return () => {
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [onClose])

  if (!location) {
    return null
  }

  return (
    <div
      className="location-modal-overlay"
      onClick={onClose}
    >
      <div
        className="location-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="location-modal-title"
        onClick={(event) => event.stopPropagation()}
      >
        <button
          className="location-modal-close"
          onClick={onClose}
          aria-label="Close location details"
        >
          &times;
        </button>

        <div className="location-modal-content">
          <span className="location-modal-label">
            LANDMARK
          </span>

          <h2 id="location-modal-title">
            {location.name}
          </h2>

          {location.description && (
            <section className="location-modal-section">
              <h3>Description</h3>
              <p>{location.description}</p>
            </section>
          )}

          {location.significance && (
            <section className="location-modal-section">
              <h3>Significance</h3>
              <p>{location.significance}</p>
            </section>
          )}

          <div className="location-modal-coordinates">
            <span>Location coordinates</span>
            <p>
              {Number(location.latitude).toFixed(6)},
              {' '}
              {Number(location.longitude).toFixed(6)}
            </p>
          </div>
        </div>
      </div>
    </div>
  )
}

function MapView({ locations = [] }) {
  const [selectedLocation, setSelectedLocation] = useState(null)

  const mapTilerKey = import.meta.env.VITE_MAPTILER_API_KEY

  if (!mapTilerKey) {
    return <p>MapTiler API key is missing. Check your .env.local file.</p>
  }

  const validLocations = locations.filter((location) => {
    return (
      location.latitude != null &&
      location.longitude != null &&
      Number.isFinite(Number(location.latitude)) &&
      Number.isFinite(Number(location.longitude))
    )
  })

  return (
    <div className="map-view-shell">
      <MapContainer
        center={[45.815, 15.9819]}
        zoom={13}
        scrollWheelZoom={true}
        style={{ height: '100%', width: '100%' }}
      >
        <TileLayer
          url={`https://api.maptiler.com/maps/streets-v4/{z}/{x}/{y}.png?key=${mapTilerKey}`}
          tileSize={512}
          zoomOffset={-1}
          minZoom={1}
          attribution='&copy; <a href="https://www.maptiler.com/copyright/">MapTiler</a> &copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>'
        />

        {validLocations.map((location) => (
          <Marker
            key={location.id}
            position={[
              Number(location.latitude),
              Number(location.longitude),
            ]}
            eventHandlers={{
              click: () => setSelectedLocation(location),
            }}
          />
        ))}

        <MapBounds locations={validLocations} />
        <MapInteraction onMapClick={() => setSelectedLocation(null)} />
      </MapContainer>

      <LocationModal
        location={selectedLocation}
        onClose={() => setSelectedLocation(null)}
      />
    </div>
  )
}

export default MapView
