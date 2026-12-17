import { useEffect, useState } from 'react'
import { getReservationLandmarks } from '../api/reservationClient.js'
import MapView from '../components/map/MapView'

function MapsPage({ reservationId }) {
  const [locations, setLocations] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let cancelled = false

    async function loadLandmarks() {
      if (!reservationId) {
        setError('Reservation ID is missing.')
        setLoading(false)
        return
      }

      setLoading(true)
      setError('')

      try {
        const data = await getReservationLandmarks(reservationId)

        if (!cancelled) {
          setLocations(Array.isArray(data) ? data : [])
        }
      } catch (e) {
        if (!cancelled) {
          setError(e.message || 'Failed to load landmarks.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    loadLandmarks()

    return () => {
      cancelled = true
    }
  }, [reservationId])

  return (
    <div className="page-container">
      <div style={{ marginBottom: '1rem' }}>
        <h2 style={{ margin: '0 0 0.4rem 0' }}>Trip Map</h2>
        <p style={{ margin: 0, color: '#64748b' }}>
          Explore the landmarks included in your reserved trip.
        </p>
      </div>

      {loading ? (
        <p>Loading landmarks...</p>
      ) : error ? (
        <div className="error-banner" role="alert">
          {error}
        </div>
      ) : (
        <>
          {locations.length === 0 && (
            <p style={{ color: '#64748b', marginBottom: '1rem' }}>
              This trip does not have any landmarks yet.
            </p>
          )}

          <div
            style={{
              width: '100%',
              height: 'calc(100vh - 200px)',
              minHeight: '400px',
              borderRadius: '12px',
              overflow: 'hidden',
            }}
          >
            <MapView locations={locations} />
          </div>
        </>
      )}
    </div>
  )
}

export default MapsPage