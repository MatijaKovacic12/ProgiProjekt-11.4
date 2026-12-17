import { useEffect } from 'react'
import { MapContainer, TileLayer, Marker, Popup, useMap } from 'react-leaflet'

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

function MapView({ locations = [] }) {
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
        >
          <Popup>
            <div>
              <strong>{location.name}</strong>

              {location.description && (
                <p style={{ margin: '0.4rem 0' }}>
                  {location.description}
                </p>
              )}

              {location.significance && (
                <p style={{ margin: 0, color: '#64748b' }}>
                  {location.significance}
                </p>
              )}
            </div>
          </Popup>
        </Marker>
      ))}

      <MapBounds locations={validLocations} />
    </MapContainer>
  )
}

export default MapView