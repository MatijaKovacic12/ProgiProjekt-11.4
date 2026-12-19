
import { useEffect, useMemo, useRef, useState } from 'react'
import {
  MapContainer,
  TileLayer,
  Marker,
  Circle,
  CircleMarker,
  Tooltip,
  useMap,
  useMapEvents,
} from 'react-leaflet'

const DEFAULT_POI_RADIUS_METERS = 100
const POI_PREVIEW_DISTANCE_METERS = 20
const MAX_GPS_ACCURACY_METERS = 50
const MIN_ACCURACY_CIRCLE_METERS = 30

const SMOOTHING_DISTANCE_LIMIT_METERS = 100

function calculateDistanceMeters(pointA, pointB) {
  const earthRadius = 6371000
  const toRadians = (degrees) => degrees * (Math.PI / 180)

  const latitudeDifference = toRadians(
    pointB.latitude - pointA.latitude
  )

  const longitudeDifference = toRadians(
    pointB.longitude - pointA.longitude
  )

  const latitudeA = toRadians(pointA.latitude)
  const latitudeB = toRadians(pointB.latitude)

  const a =
    Math.sin(latitudeDifference / 2) ** 2 +
    Math.cos(latitudeA) *
      Math.cos(latitudeB) *
      Math.sin(longitudeDifference / 2) ** 2

  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))

  return earthRadius * c
}

function calculateExitRadius(radius, accuracy) {
  const toleranceFactor = Math.max(
    0.15,
    Math.min(accuracy / 100, 0.5)
  )

  return radius + radius * toleranceFactor
}

function getSmoothingDuration(distance) {
  if (distance <= 3) return 1200
  if (distance <= 10) return 1000
  if (distance <= 25) return 900
  if (distance <= 50) return 800
  return 700
}

function easeInOut(progress) {
  return 0.5 - Math.cos(Math.PI * progress) / 2
}

function getDriftPosition(anchor, amplitude, elapsedTime) {
  const seconds = elapsedTime / 1000

  const latitudeOffset =
    Math.sin(seconds * 0.8) * amplitude

  const longitudeOffset =
    Math.cos(seconds * 0.65) * amplitude

  const latitude =
    anchor.latitude + latitudeOffset / 111320

  const longitudeScale =
    111320 * Math.cos(anchor.latitude * Math.PI / 180)

  const longitude =
    anchor.longitude +
    longitudeOffset / Math.max(Math.abs(longitudeScale), 1)

  return {
    latitude,
    longitude,
    accuracy: anchor.accuracy,
  }
}

function MapBounds({ locations }) {
  const map = useMap()

  useEffect(() => {
    if (locations.length === 0) return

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
    click: (event) => onMapClick(event.latlng),
  })

  return null
}

function MapController({ userPosition, recenterKey }) {
  const map = useMap()
  const positionRef = useRef(userPosition)

  positionRef.current = userPosition

  useEffect(() => {
    if (recenterKey === 0 || !positionRef.current) return

    const position = positionRef.current

    map.setView(
      [position.latitude, position.longitude],
      16
    )
  }, [recenterKey, map])

  return null
}

// location details
function LocationModal({ location, onClose }) {
  useEffect(() => {
    function handleKeyDown(event) {
      if (event.key === 'Escape') onClose()
    }

    window.addEventListener('keydown', handleKeyDown)

    return () => {
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [onClose])

  if (!location) return null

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

function DevToolsMenu({
  isOpen,
  setIsOpen,
  isTestMode,
  isAccuracySimulationEnabled,
  setIsAccuracySimulationEnabled,
  simulatedAccuracy,
  setSimulatedAccuracy,
  isDitheringEnabled,
  setIsDitheringEnabled,
  ditheringAmplitude,
  setDitheringAmplitude,
  isSmoothingEnabled,
  setIsSmoothingEnabled,
  hasTestPosition,
}) {
  const controlsDisabled = !isTestMode || !hasTestPosition

  return (
    <div className="map-dev-tools">
      <button
        type="button"
        className={`map-dev-tools-toggle ${isOpen ? 'active' : ''}`}
        onClick={() => setIsOpen((previous) => !previous)}
        aria-expanded={isOpen}
        aria-label="Open developer map settings"
      >
        DEV ⚙
      </button>

      {isOpen && (
        <div className="map-dev-tools-panel">
          <div className="map-dev-tools-header">
            <strong>Map developer tools</strong>

            <button
              type="button"
              className="map-dev-tools-close"
              onClick={() => setIsOpen(false)}
              aria-label="Close developer settings"
            >
              &times;
            </button>
          </div>

          {!isTestMode && (
            <p className="map-dev-tools-hint">
              Enable Test mode to use these simulations.
            </p>
          )}

          {isTestMode && !hasTestPosition && (
            <p className="map-dev-tools-hint">
              Click on the map to set a test location first.
            </p>
          )}

          {/* gps accuracy */}
          <div className="map-dev-tools-section">
            <label className="map-dev-tools-option">
              <input
                type="checkbox"
                checked={isAccuracySimulationEnabled}
                disabled={controlsDisabled}
                onChange={(event) =>
                  setIsAccuracySimulationEnabled(
                    event.target.checked
                  )
                }
              />

              <span>Simulate GPS accuracy</span>
            </label>

            <div className="map-dev-tools-slider-row">
              <span>Accuracy</span>
              <strong>{simulatedAccuracy} m</strong>
            </div>

            <input
              className="map-dev-tools-slider"
              type="range"
              min="0"
              max="100"
              step="5"
              value={simulatedAccuracy}
              disabled={
                controlsDisabled ||
                !isAccuracySimulationEnabled
              }
              onChange={(event) =>
                setSimulatedAccuracy(Number(event.target.value))
              }
            />

            <p className="map-dev-tools-description">
              Above 50 m, POI detection pauses.
            </p>
          </div>

          {/* gps drift */}
          <div className="map-dev-tools-section">
            <label className="map-dev-tools-option">
              <input
                type="checkbox"
                checked={isDitheringEnabled}
                disabled={controlsDisabled}
                onChange={(event) =>
                  setIsDitheringEnabled(event.target.checked)
                }
              />

              <span>Simulate GPS drift</span>
            </label>

            <div className="map-dev-tools-slider-row">
              <span>Drift amplitude</span>
              <strong>{ditheringAmplitude} m</strong>
            </div>

            <input
              className="map-dev-tools-slider"
              type="range"
              min="1"
              max="15"
              step="1"
              value={ditheringAmplitude}
              disabled={controlsDisabled || !isDitheringEnabled}
              onChange={(event) =>
                setDitheringAmplitude(Number(event.target.value))
              }
            />

            <p className="map-dev-tools-description">
              Simulates continuous movement around the test point.
            </p>
          </div>

          {/* smoothing */}
          <div className="map-dev-tools-section">
            <label className="map-dev-tools-option">
              <input
                type="checkbox"
                checked={isSmoothingEnabled}
                disabled={controlsDisabled}
                onChange={(event) =>
                  setIsSmoothingEnabled(event.target.checked)
                }
              />

              <span>Enable marker smoothing</span>
            </label>

            <p className="map-dev-tools-description">
              Smooths marker movement between position updates.
            </p>
          </div>
        </div>
      )}
    </div>
  )
}

// main map component
function MapView({ locations = [] }) {
  const [selectedLocation, setSelectedLocation] = useState(null)

  const [userPosition, setUserPosition] = useState(null)

  const [smoothedUserPosition, setSmoothedUserPosition] =
    useState(null)

  const [gpsStatus, setGpsStatus] = useState('idle')
  const [gpsError, setGpsError] = useState('')
  const [recenterKey, setRecenterKey] = useState(0)

  const [isTestMode, setIsTestMode] = useState(false)
  const [testAnchorPosition, setTestAnchorPosition] =
    useState(null)
  const [testPosition, setTestPosition] = useState(null)

  const [isDevMenuOpen, setIsDevMenuOpen] = useState(false)

  const [isAccuracySimulationEnabled, setIsAccuracySimulationEnabled] =
    useState(false)
  const [simulatedAccuracy, setSimulatedAccuracy] = useState(65)

  const [isDitheringEnabled, setIsDitheringEnabled] =
    useState(false)
  const [ditheringAmplitude, setDitheringAmplitude] =
    useState(5)

  const [isSmoothingEnabled, setIsSmoothingEnabled] =
    useState(true)

  const [proximityResults, setProximityResults] = useState([])

  const proximityRef = useRef(new Map())
  const watchIdRef = useRef(null)

  const smoothedPositionRef = useRef(null)
  const animationFrameRef = useRef(null)
  const driftAnimationFrameRef = useRef(null)

  const mapTilerKey = import.meta.env.VITE_MAPTILER_API_KEY

  // locations
  const validLocations = useMemo(() => {
    return locations.filter((location) => {
      return (
        location.latitude != null &&
        location.longitude != null &&
        Number.isFinite(Number(location.latitude)) &&
        Number.isFinite(Number(location.longitude))
      )
    })
  }, [locations])


  const rawPosition = isTestMode
    ? testPosition
    : userPosition

  const displayedPosition = smoothedUserPosition


  // smoothing
  useEffect(() => {
    if (!rawPosition) {
      smoothedPositionRef.current = null
      setSmoothedUserPosition(null)
      return
    }

    const targetPosition = {
      latitude: rawPosition.latitude,
      longitude: rawPosition.longitude,
      accuracy: rawPosition.accuracy,
    }

    if (animationFrameRef.current !== null) {
      cancelAnimationFrame(animationFrameRef.current)
      animationFrameRef.current = null
    }

    if (!isSmoothingEnabled) {
      smoothedPositionRef.current = targetPosition
      setSmoothedUserPosition(targetPosition)
      return
    }

    if (!smoothedPositionRef.current) {
      smoothedPositionRef.current = targetPosition
      setSmoothedUserPosition(targetPosition)
      return
    }

    const startPosition = {
      ...smoothedPositionRef.current,
    }

    const distance = calculateDistanceMeters(
      startPosition,
      targetPosition
    )

    if (distance > SMOOTHING_DISTANCE_LIMIT_METERS) {
      smoothedPositionRef.current = targetPosition
      setSmoothedUserPosition(targetPosition)
      return
    }

    if (distance < 0.1) {
      const updatedPosition = {
        ...startPosition,
        accuracy: targetPosition.accuracy,
      }

      smoothedPositionRef.current = updatedPosition
      setSmoothedUserPosition(updatedPosition)
      return
    }

    const duration = getSmoothingDuration(distance)
    let animationStartTime = null

    function animate(timestamp) {
      if (animationStartTime === null) {
        animationStartTime = timestamp
      }

      const elapsed = timestamp - animationStartTime
      const progress = Math.min(elapsed / duration, 1)
      const easedProgress = easeInOut(progress)

      const nextPosition = {
        latitude:
          startPosition.latitude +
          (targetPosition.latitude - startPosition.latitude) *
            easedProgress,

        longitude:
          startPosition.longitude +
          (targetPosition.longitude - startPosition.longitude) *
            easedProgress,

        accuracy: targetPosition.accuracy,
      }

      smoothedPositionRef.current = nextPosition
      setSmoothedUserPosition(nextPosition)

      if (progress < 1) {
        animationFrameRef.current =
          requestAnimationFrame(animate)
      } else {
        smoothedPositionRef.current = targetPosition
        setSmoothedUserPosition(targetPosition)
        animationFrameRef.current = null
      }
    }

    animationFrameRef.current = requestAnimationFrame(animate)

    return () => {
      if (animationFrameRef.current !== null) {
        cancelAnimationFrame(animationFrameRef.current)
        animationFrameRef.current = null
      }
    }
  }, [rawPosition, isSmoothingEnabled])

  // gps drift simulation
  useEffect(() => {
    if (
      !import.meta.env.DEV ||
      !isTestMode ||
      !isDitheringEnabled ||
      !testAnchorPosition
    ) {
      return
    }

    let startTime = null
    let lastUpdateTime = 0

    function animateDrift(timestamp) {
      if (startTime === null) {
        startTime = timestamp
      }

      if (timestamp - lastUpdateTime >= 200) {
        const elapsedTime = timestamp - startTime

        const driftedPosition = getDriftPosition(
          testAnchorPosition,
          ditheringAmplitude,
          elapsedTime
        )

        setTestPosition(driftedPosition)
        lastUpdateTime = timestamp
      }

      driftAnimationFrameRef.current =
        requestAnimationFrame(animateDrift)
    }

    driftAnimationFrameRef.current =
      requestAnimationFrame(animateDrift)

    return () => {
      if (driftAnimationFrameRef.current !== null) {
        cancelAnimationFrame(driftAnimationFrameRef.current)
        driftAnimationFrameRef.current = null
      }
    }
  }, [
    isTestMode,
    isDitheringEnabled,
    testAnchorPosition,
    ditheringAmplitude,
  ])

  // gps accuracy simulation
  useEffect(() => {
    if (!isTestMode || !testAnchorPosition) return

    const accuracy = isAccuracySimulationEnabled
      ? simulatedAccuracy
      : 0

    setTestPosition((previous) => {
      if (!previous) {
        return {
          ...testAnchorPosition,
          accuracy,
        }
      }

      return {
        ...previous,
        accuracy,
      }
    })

    setTestAnchorPosition((previous) => {
      if (!previous) return previous

      return {
        ...previous,
        accuracy,
      }
    })
  }, [
    isAccuracySimulationEnabled,
    simulatedAccuracy,
    isTestMode,
  ])

  // reset drift position
  useEffect(() => {
    if (
      !isTestMode ||
      isDitheringEnabled ||
      !testAnchorPosition
    ) {
      return
    }

    setTestPosition({
      ...testAnchorPosition,
      accuracy: isAccuracySimulationEnabled
        ? simulatedAccuracy
        : 0,
    })
  }, [
    isDitheringEnabled,
    isTestMode,
    testAnchorPosition,
    isAccuracySimulationEnabled,
    simulatedAccuracy,
  ])

  // gps cleanup
  useEffect(() => {
    return () => {
      if (watchIdRef.current !== null) {
        navigator.geolocation.clearWatch(watchIdRef.current)
      }

      if (animationFrameRef.current !== null) {
        cancelAnimationFrame(animationFrameRef.current)
      }

      if (driftAnimationFrameRef.current !== null) {
        cancelAnimationFrame(driftAnimationFrameRef.current)
      }
    }
  }, [])

  // gps tracking
  function startLocationTracking() {
    if (!navigator.geolocation) {
      setGpsStatus('error')
      setGpsError('Your browser does not support geolocation.')
      return
    }

    if (watchIdRef.current !== null) {
      navigator.geolocation.clearWatch(watchIdRef.current)
      watchIdRef.current = null
    }

    setGpsStatus('loading')
    setGpsError('')

    watchIdRef.current = navigator.geolocation.watchPosition(
      (position) => {
        setUserPosition({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          accuracy: position.coords.accuracy,
        })

        setGpsStatus('active')
        setGpsError('')
      },
      (error) => {
        let message = 'Unable to retrieve your location.'

        if (error.code === error.PERMISSION_DENIED) {
          message =
            'Location permission was denied. Please allow location access in your browser.'
        } else if (error.code === error.POSITION_UNAVAILABLE) {
          message = 'Your current location is unavailable.'
        } else if (error.code === error.TIMEOUT) {
          message =
            'Getting your location timed out. Please try again.'
        }

        if (watchIdRef.current !== null) {
          navigator.geolocation.clearWatch(watchIdRef.current)
          watchIdRef.current = null
        }

        setGpsStatus('error')
        setGpsError(message)
      },
      {
        enableHighAccuracy: true,
        timeout: 15000,
        maximumAge: 5000,
      }
    )
  }

  // test mode
  function toggleTestMode() {
    const nextTestMode = !isTestMode

    if (nextTestMode && watchIdRef.current !== null) {
      navigator.geolocation.clearWatch(watchIdRef.current)
      watchIdRef.current = null

      setGpsStatus('idle')
      setGpsError('')
    }

    if (animationFrameRef.current !== null) {
      cancelAnimationFrame(animationFrameRef.current)
      animationFrameRef.current = null
    }

    if (driftAnimationFrameRef.current !== null) {
      cancelAnimationFrame(driftAnimationFrameRef.current)
      driftAnimationFrameRef.current = null
    }

    setIsTestMode(nextTestMode)
    setTestAnchorPosition(null)
    setTestPosition(null)
    setSelectedLocation(null)
    setRecenterKey(0)

    proximityRef.current.clear()
    setProximityResults([])
  }

  function handleTestMapClick(latlng) {
    const accuracy = isAccuracySimulationEnabled
      ? simulatedAccuracy
      : 0

    const newPosition = {
      latitude: latlng.lat,
      longitude: latlng.lng,
      accuracy,
    }

    setTestAnchorPosition(newPosition)
    setTestPosition(newPosition)
    setSelectedLocation(null)
  }

  // proximity detection
  useEffect(() => {
    if (!rawPosition) return

    if (!isTestMode && gpsStatus !== 'active') return

    const accuracy = Number(rawPosition.accuracy)

    if (
      !Number.isFinite(accuracy) ||
      accuracy > MAX_GPS_ACCURACY_METERS
    ) {
      return
    }

    const nextResults = []

    const currentLocationIds = new Set(
      validLocations.map((location) => String(location.id))
    )

    for (const locationId of proximityRef.current.keys()) {
      if (!currentLocationIds.has(locationId)) {
        proximityRef.current.delete(locationId)
      }
    }

    validLocations.forEach((location) => {
      const locationId = String(location.id)

      const locationPosition = {
        latitude: Number(location.latitude),
        longitude: Number(location.longitude),
      }

      const distance = calculateDistanceMeters(
        rawPosition,
        locationPosition
      )

      const radius = DEFAULT_POI_RADIUS_METERS

      const previousState =
        proximityRef.current.get(locationId) || {
          inside: false,
          exitRadius: null,
        }

      let inside = previousState.inside
      let exitRadius = previousState.exitRadius

      if (inside) {
        if (distance > exitRadius) {
          inside = false
          exitRadius = null
        }
      } else if (distance <= radius) {
        inside = true
        exitRadius = calculateExitRadius(radius, accuracy)
      }

      const isNearby =
        inside ||
        distance <= radius + POI_PREVIEW_DISTANCE_METERS

      proximityRef.current.set(locationId, {
        inside,
        exitRadius,
      })

      nextResults.push({
        location,
        distance,
        radius,
        inside,
        exitRadius,
        isNearby,
      })
    })

    setProximityResults(nextResults)
  }, [
    rawPosition,
    gpsStatus,
    isTestMode,
    validLocations,
  ])

  // two closest locations
  const displayedLocations = useMemo(() => {
    return proximityResults
      .filter((result) => result.isNearby)
      .sort((a, b) => a.distance - b.distance)
      .slice(0, 2)
      .map((result, index) => ({
        ...result,
        rank: index + 1,
      }))
  }, [proximityResults])

  const displayedLocationIds = useMemo(() => {
    return new Set(
      displayedLocations.map((result) =>
        String(result.location.id)
      )
    )
  }, [displayedLocations])

  if (!mapTilerKey) {
    return (
      <p>
        MapTiler API key is missing. Check your .env.local file.
      </p>
    )
  }

  // render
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

        {/* poi circles */}

        {displayedLocations.map((result) => {
          const isClosest = result.rank === 1

          return (
            <Circle
              key={`radius-${result.location.id}`}
              center={[
                Number(result.location.latitude),
                Number(result.location.longitude),
              ]}
              radius={result.radius}
              interactive={false}
              pathOptions={
                isClosest
                  ? {
                      color: '#16a34a',
                      weight: 3,
                      opacity: 0.9,
                      fillColor: '#16a34a',
                      fillOpacity: 0.13,
                    }
                  : {
                      color: '#2563eb',
                      weight: 2.5,
                      opacity: 0.8,
                      dashArray: '7 7',
                      fillColor: '#2563eb',
                      fillOpacity: 0.07,
                    }
              }
            />
          )
        })}

        {/* pins and popups */}

        {validLocations.map((location) => {
          const locationId = String(location.id)

          const proximityResult = proximityResults.find(
            (result) =>
              String(result.location.id) === locationId
          )

          const displayedResult = displayedLocations.find(
            (result) =>
              String(result.location.id) === locationId
          )

          const isDisplayed = displayedLocationIds.has(locationId)

          const showTooltip =
            isDisplayed && proximityResult?.inside === true

          const isClosest = displayedResult?.rank === 1

          const shortDescription =
            location.description?.trim() || 'No description available.'

          return (
            <Marker
              key={location.id}
              position={[
                Number(location.latitude),
                Number(location.longitude),
              ]}
              zIndexOffset={
                isDisplayed
                  ? isClosest
                    ? 2000
                    : 1000
                  : 0
              }
              eventHandlers={{
                click: () => setSelectedLocation(location),
              }}
            >
              {showTooltip && (
                <Tooltip
                  permanent
                  direction="top"
                  offset={[-15, -12]}
                  opacity={1}
                  className={
                    isClosest
                      ? 'poi-tooltip poi-tooltip-closest'
                      : 'poi-tooltip poi-tooltip-second'
                  }
                >
                  <div className="poi-tooltip-content">
                    <strong>{location.name}</strong>
                    <span>{shortDescription}</span>
                  </div>
                </Tooltip>
              )}
            </Marker>
          )
        })}

        {/* gps accuracy circle */}

        {displayedPosition &&
          displayedPosition.accuracy >= MIN_ACCURACY_CIRCLE_METERS &&
          (isTestMode || gpsStatus === 'active') && (
            <Circle
              center={[
                displayedPosition.latitude,
                displayedPosition.longitude,
              ]}
              radius={displayedPosition.accuracy}
              interactive={false}
              pathOptions={{
                color: '#2563eb',
                weight: 2,
                opacity: 0.7,
                fillColor: '#3b82f6',
                fillOpacity: 0.12,
              }}
            />
          )}

        {displayedPosition && (
          <CircleMarker
            center={[
              displayedPosition.latitude,
              displayedPosition.longitude,
            ]}
            radius={9}
            pathOptions={{
              color: '#ffffff',
              weight: 3,
              fillColor: '#2563eb',
              fillOpacity: 1,
            }}
          />
        )}

        <MapBounds locations={validLocations} />

        <MapController
          userPosition={displayedPosition}
          recenterKey={recenterKey}
        />

        <MapInteraction
          onMapClick={(latlng) => {
            if (isTestMode) {
              handleTestMapClick(latlng)
            } else {
              setSelectedLocation(null)
            }
          }}
        />
      </MapContainer>

      {/* dev tools */}

      {import.meta.env.DEV && (
        <DevToolsMenu
          isOpen={isDevMenuOpen}
          setIsOpen={setIsDevMenuOpen}
          isTestMode={isTestMode}
          isAccuracySimulationEnabled={isAccuracySimulationEnabled}
          setIsAccuracySimulationEnabled={
            setIsAccuracySimulationEnabled
          }
          simulatedAccuracy={simulatedAccuracy}
          setSimulatedAccuracy={setSimulatedAccuracy}
          isDitheringEnabled={isDitheringEnabled}
          setIsDitheringEnabled={setIsDitheringEnabled}
          ditheringAmplitude={ditheringAmplitude}
          setDitheringAmplitude={setDitheringAmplitude}
          isSmoothingEnabled={isSmoothingEnabled}
          setIsSmoothingEnabled={setIsSmoothingEnabled}
          hasTestPosition={Boolean(testAnchorPosition)}
        />
      )}

      <div className="map-gps-controls">
        {import.meta.env.DEV && (
          <button
            type="button"
            className={`map-test-button ${isTestMode ? 'active' : ''}`}
            onClick={toggleTestMode}
          >
            {isTestMode ? 'Exit test mode' : 'Test mode'}
          </button>
        )}

        {isTestMode && (
          <p className="map-test-instruction">
            {testPosition
              ? 'Click anywhere on the map to move the test marker.'
              : 'Click on the map to set your test location.'}
          </p>
        )}

        <button
          type="button"
          className="map-gps-button"
          onClick={
            isTestMode
              ? () => {
                  if (testPosition) {
                    setRecenterKey((previous) => previous + 1)
                  }
                }
              : gpsStatus === 'active'
                ? () => setRecenterKey((previous) => previous + 1)
                : startLocationTracking
          }
          disabled={
            isTestMode
              ? !testPosition
              : gpsStatus === 'loading'
          }
        >
          {isTestMode
            ? testPosition
              ? 'Center on test location'
              : 'Set location on map'
            : gpsStatus === 'loading'
              ? 'Getting location...'
              : gpsStatus === 'active'
                ? 'Center on my location'
                : gpsStatus === 'error'
                  ? 'Try location again'
                  : 'Use my location'}
        </button>

        {!isTestMode && gpsError && (
          <p className="map-gps-error" role="alert">
            {gpsError}
          </p>
        )}
      </div>

      {/* location details */}

      <LocationModal
        location={selectedLocation}
        onClose={() => setSelectedLocation(null)}
      />
    </div>
  )
}

export default MapView
