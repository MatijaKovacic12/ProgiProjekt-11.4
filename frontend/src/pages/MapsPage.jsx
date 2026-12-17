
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
    <div className="maps-page">
      {loading ? (
        <p className="maps-message">Loading landmarks...</p>
      ) : error ? (
        <div className="error-banner" role="alert">
          {error}
        </div>
      ) : (
        <>
          {locations.length === 0 && (
            <p className="maps-message">
              This trip does not have any landmarks yet.
            </p>
          )}

          <div className="maps-frame">
            <MapView locations={locations} />
          </div>
        </>
      )}
    </div>
  )
}

export default MapsPage
