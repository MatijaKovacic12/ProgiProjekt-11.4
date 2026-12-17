import { MapContainer, TileLayer } from 'react-leaflet'

function MapView() {
  const mapTilerKey = import.meta.env.VITE_MAPTILER_API_KEY

  if (!mapTilerKey) {
    return <p>MapTiler API key is missing. Check your .env.local file.</p>
  }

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
    </MapContainer>
  )
}

export default MapView
