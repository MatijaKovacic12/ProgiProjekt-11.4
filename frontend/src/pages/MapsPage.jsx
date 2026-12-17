
import MapView from '../components/map/MapView'

function MapsPage() {
  return (
    <div className="page-container">
      <div
        style={{
          width: '100%',
          height: 'calc(100vh - 140px)',
          minHeight: '400px',
          borderRadius: '12px',
          overflow: 'hidden',
        }}
      >
        <MapView />
      </div>
    </div>
  )
}

export default MapsPage
