
import { useEffect, useState } from 'react'
import { getReservationLandmarks } from '../api/reservationClient.js'
import MapView from '../components/map/MapView'

const MAX_ATTEMPTS = 3

function wait(milliseconds) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds))
}

function MapsPage({ reservationId }) {
  const [locations, setLocations] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [retryKey, setRetryKey] = useState(0)

  useEffect(() => {
    let cancelled = false

    async function loadLandmarks() {
      setLocations([])
      setError('')
      setLoading(true)

      if (!reservationId) {
        setError('Reservation ID is missing.')
        setLoading(false)
        return
      }

      let lastError = null

      for (let attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
        if (cancelled) return

        try {
          const data = await getReservationLandmarks(reservationId)

          if (cancelled) return

          setLocations(Array.isArray(data) ? data : [])
          setError('')
          return
        } catch (requestError) {
          lastError = requestError

          if (attempt < MAX_ATTEMPTS) {
            await wait(attempt * 1000)
          }
        }
      }

      if (!cancelled) {
        setError(
          lastError?.message || 'Unable to load landmarks. Please try again.'
        )
      }
    }

    loadLandmarks().finally(() => {
      if (!cancelled) {
        setLoading(false)
      }
    })

    return () => {
      cancelled = true
    }
  }, [reservationId, retryKey])

  function handleRetry() {
    setRetryKey((previous) => previous + 1)
  }

  return (
    <div className="maps-page">
      <div className="maps-frame">
        <MapView locations={locations} />
      </div>

      {loading && (
        <div className="maps-status maps-status-loading" role="status">
          Loading landmarks...
        </div>
      )}

      {!loading && error && (
        <div className="maps-status maps-status-error" role="alert">
          <span>{error}</span>

          {reservationId && (
            <button
              type="button"
              onClick={handleRetry}
              className="maps-retry-button"
            >
              Try again
            </button>
          )}
        </div>
      )}

      {!loading && !error && locations.length === 0 && (
        <div className="maps-status maps-status-empty" role="status">
          This trip does not have any landmarks yet.
        </div>
      )}
    </div>
  )
}

export default MapsPage
