import { useState, useEffect, useRef } from 'react';
import { getTripsPage } from './api/tripClient.js';
import { EMPTY_FILTERS, buildTripCriteria, validateFilters } from './tourFilters.js';
import LoginPage from './pages/LoginPage.jsx';
import TourSearchPage from './pages/TourSearchPage.jsx';
import TourDetailsPage from './pages/TourDetailsPage.jsx';
import MapsPage from './pages/MapsPage.jsx';
import MyBookingsPage from './pages/MyBookingsPage.jsx';
import GuideDashboardPage from './pages/GuideDashboardPage.jsx';
import AdminManagementPage from './pages/AdminManagementPage.jsx';
import OrganizerAssignmentPage from './pages/OrganizerAssignmentPage.jsx';
import AgencyDashboardPage from './pages/AgencyDashboardPage.jsx';
import ProfileMenu from './components/ProfileMenu.jsx';
import { getCurrentUser, logout } from './api/authClient.js';
import {
  clearLoginPending,
  clearLoginReturn,
  rememberLoginOrigin,
  takeLoginReturnPath,
} from './loginReturn.js';
import { ROLE_HOME, ROUTE_ROLES } from './roleRoutes.js';

const TOURS_PAGE_SIZE = 15;

function App() {
  const [currentPath, setCurrentPath] = useState(
    () => (window.location.pathname === '/' ? '/tours' : window.location.pathname)
  );
  const [currentUser, setCurrentUser] = useState(null);
  const [testRole, setTestRole] = useState(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [logoutError, setLogoutError] = useState('');
  const authRequestId = useRef(0);

  const userRole = currentUser?.role ?? testRole ?? 'unregistered';

  const [tours, setTours] = useState([]);
  const [loadingTours, setLoadingTours] = useState(true);
  const [toursPage, setToursPage] = useState(0);
  const [hasMoreTours, setHasMoreTours] = useState(false);
  const [loadingMoreTours, setLoadingMoreTours] = useState(false);
  const [totalTours, setTotalTours] = useState(0);
  const [toursError, setToursError] = useState(null);

  // filteri pretrage žive ovdje da ostanu zapamćeni kad se otvori detalj izleta i vrati na popis
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const filtersError = validateFilters(filters);

  // svaki novi dohvat dobije broj; odgovor starijeg dohvata se ignorira
  const requestId = useRef(0);
  const lastFetchedKey = useRef(null);

  const filtersKey = JSON.stringify(filters);

  const loadMoreTours = () => {
    const nextPage = toursPage + 1;
    const myRequest = requestId.current;
    setLoadingMoreTours(true);
    getTripsPage(nextPage, TOURS_PAGE_SIZE, buildTripCriteria(filters))
        .then((data) => {
          if (myRequest !== requestId.current) return;
          setTours((prev) => [...prev, ...data.content]);
          setToursPage(nextPage);
          setHasMoreTours(nextPage + 1 < data.totalPages);
          setTotalTours(data.totalElements);
        })
        .catch((err) => {
          if (myRequest !== requestId.current) return;
          console.error('Greška pri dohvaćanju dodatnih izleta:', err);
          setToursError(err.message);
        })
        .finally(() => {
          if (myRequest === requestId.current) setLoadingMoreTours(false);
        });
  };

  // kod svake promjene filtera dohvaća se stranica 0 s kriterijima na backendu (promjene se grupiraju 300 ms)
  useEffect(() => {
    if (currentPath !== '/tours' && currentPath !== '/') return undefined;
    if (filtersError) return undefined; // nevaljan raspon: ne mijenjaj prikazane rezultate

    const delay = lastFetchedKey.current === null || lastFetchedKey.current === filtersKey ? 0 : 300;
    const timer = setTimeout(() => {
      const myRequest = ++requestId.current;
      lastFetchedKey.current = filtersKey;
      setLoadingTours(true);
      setLoadingMoreTours(false);
      getTripsPage(0, TOURS_PAGE_SIZE, buildTripCriteria(filters))
          .then((data) => {
            if (myRequest !== requestId.current) return;
            setTours(data.content);
            setToursPage(0);
            setHasMoreTours(data.totalPages > 1);
            setTotalTours(data.totalElements);
            setToursError(null);
          })
          .catch((err) => {
            if (myRequest !== requestId.current) return;
            console.error('Greška pri dohvaćanju izleta u App.jsx:', err);
            setToursError(err.message);
          })
          .finally(() => {
            if (myRequest === requestId.current) setLoadingTours(false);
          });
    }, delay);

    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentPath, filtersKey]);

  useEffect(() => {
    if (window.location.pathname === '/') {
      window.history.replaceState({}, '', '/tours');
    }

    const handlePopState = () => {
      const path = window.location.pathname === '/' ? '/tours' : window.location.pathname;
      setCurrentPath(path);
    };

    window.addEventListener('popstate', handlePopState);
    return () => window.removeEventListener('popstate', handlePopState);
  }, []);

  // if user is logged in on backend (OAuth), use their real role
  useEffect(() => {
    const refreshUser = async () => {
      const myRequest = ++authRequestId.current;
      try {
        const user = await getCurrentUser();
        if (myRequest !== authRequestId.current) return;
        setCurrentUser(user);

        if (user) {
          const returnPath = takeLoginReturnPath();
          if (returnPath) {
            window.history.replaceState({}, '', returnPath);
            setCurrentPath(window.location.pathname);
          }
        } else {
          setLogoutError('');
          clearLoginPending();
        }
      } catch (err) {
        console.error('Failed to refresh login state:', err);
      } finally {
        if (myRequest === authRequestId.current) setAuthLoading(false);
      }
    };

    refreshUser();
    window.addEventListener('focus', refreshUser);
    return () => window.removeEventListener('focus', refreshUser);
  }, []);

  const navigate = (path) => {
    if (path === '/login') rememberLoginOrigin();
    window.history.pushState({}, '', path);
    setCurrentPath(path);
  };

  const handleLogout = async () => {
    setLogoutError('');
    try {
      await logout();
    } catch (err) {
      console.error('Logout failed:', err);
      setLogoutError('Logout failed. You are still logged in, please try again.');
      return;
    }
    authRequestId.current += 1;
    setAuthLoading(false);
    setCurrentUser(null);
    setTestRole(null);
    navigate('/tours');
    clearLoginReturn();
  };

  const isClientOrPublicRoute =
    currentPath === '/tours' ||
    currentPath.startsWith('/tours/') ||
    currentPath === '/my-bookings' ||
    currentPath.startsWith('/maps/');

  const isGuideRoute = currentPath === '/guide-dashboard';

  const isBackofficeRoute =
    currentPath === '/admin' ||
    currentPath === '/organizer' ||
    currentPath === '/agency-manager' ||
    currentPath === '/dashboard';

  const isSearchActive = currentPath === '/tours' || currentPath.startsWith('/tours/');
  const isMyBookingsActive = currentPath === '/my-bookings';

  const isUnregistered = userRole === 'unregistered';
  const requiredRole = ROUTE_ROLES[currentPath];
  const roleHome = ROLE_HOME[userRole];

  const renderRoute = () => {
    if (currentPath === '/tours' || currentPath === '/') {
      return (
        <TourSearchPage
          navigate={navigate}
          tours={tours}
          loading={loadingTours}
          hasMore={hasMoreTours}
          loadingMore={loadingMoreTours}
          onShowMore={loadMoreTours}
          totalElements={totalTours}
          error={toursError}
          filters={filters}
          onFiltersChange={setFilters}
          filtersError={filtersError}
        />
      );
    }
    if (currentPath === '/login') {
      return <LoginPage navigate={navigate} onSelectRole={setTestRole} />;
    }
    if (currentPath.startsWith('/tours/')) {
      const tourId = currentPath.replace('/tours/', '');
      return (
        <TourDetailsPage
          navigate={navigate}
          tourId={tourId}
          tours={tours}
          userRole={userRole}
          authLoading={authLoading}
        />
      );
    }
    if (authLoading && (requiredRole || currentPath === '/my-bookings' || currentPath.startsWith('/maps/'))) {
      return (
        <div className="page-container" style={{ textAlign: 'center', padding: '3.5rem 1rem' }}>
          <p style={{ color: '#6b7280' }}>Loading...</p>
        </div>
      );
    }
    if (requiredRole && userRole !== requiredRole) {
      return (
        <div className="page-container" style={{ textAlign: 'center', padding: '3.5rem 1rem' }}>
          <h2 style={{ color: '#111827' }}>Access Restricted</h2>
          <p style={{ color: '#4b5563', margin: '0.75rem 0 1.5rem 0' }}>
            {isUnregistered
              ? 'Please log in with an authorized account to open this page.'
              : 'Your account does not have access to this page.'}
          </p>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => navigate(isUnregistered ? '/login' : roleHome?.path ?? '/tours')}
          >
            {isUnregistered ? 'Go to Login' : `Go to ${roleHome?.label ?? 'Tours'}`}
          </button>
        </div>
      );
    }
    if (currentPath === '/my-bookings') {
      if (isUnregistered) {
        return (
          <div className="page-container" style={{ textAlign: 'center', padding: '3.5rem 1rem' }}>
            <h2 style={{ color: '#111827' }}>My Bookings</h2>
            <p style={{ color: '#4b5563', margin: '0.75rem 0 1.5rem 0' }}>
              Please log in as a registered client to view your reservations.
            </p>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate('/login')}
            >
              Go to Login
            </button>
          </div>
        );
      }
      return <MyBookingsPage navigate={navigate} />;
    }
    if (currentPath.startsWith('/maps/')) {
      if (isUnregistered) {
        return (
          <div className="page-container" style={{ textAlign: 'center', padding: '3.5rem 1rem' }}>
            <h2 style={{ color: '#111827' }}>Access Restricted</h2>
            <p style={{ color: '#4b5563', margin: '0.75rem 0 1.5rem 0' }}>
              The Maps feature is only accessible to registered clients.
            </p>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate('/tours')}
            >
              Back to Tours
            </button>
          </div>
        );
      }

      const reservationId = currentPath.replace('/maps/', '');

      return (
        <MapsPage
          reservationId={reservationId}
          navigate={navigate}
        />
      );
    }
    if (currentPath === '/guide-dashboard') {
      return <GuideDashboardPage navigate={navigate} />;
    }
    if (currentPath === '/admin') {
      return <AdminManagementPage navigate={navigate} />;
    }
    if (currentPath === '/organizer') {
      return <OrganizerAssignmentPage navigate={navigate} />;
    }
    if (currentPath === '/agency-manager' || currentPath === '/dashboard') {
      return <AgencyDashboardPage navigate={navigate} />;
    }
    return (
      <div style={{ padding: '1.5rem' }}>
        <h2>404 - Not Found</h2>
        <p>Path &apos;{currentPath}&apos; does not exist.</p>
        <button className="btn btn-primary" onClick={() => navigate('/tours')}>
          Back to Tours
        </button>
      </div>
    );
  };

  return (
    <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
      {(isClientOrPublicRoute || isGuideRoute) && (
        <>
          <header className="desktop-nav-header">
            <h1
              style={{ margin: 0, fontSize: '1.25rem', color: '#111827', cursor: 'pointer' }}
              onClick={() => navigate(isGuideRoute && userRole === 'guide' ? '/guide-dashboard' : '/tours')}
            >
              PROGI Tours
            </h1>
            <nav className="desktop-nav-links">
              {!isGuideRoute && (
                <>
                  <button
                    type="button"
                    onClick={() => navigate('/tours')}
                    className={`btn ${isSearchActive ? 'btn-primary' : 'btn-secondary'} nav-link-desktop`}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '0.45rem',
                      padding: '0.4rem 0.9rem',
                      fontSize: '0.875rem',
                    }}
                  >
                    <svg
                      width="18"
                      height="18"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      aria-hidden="true"
                    >
                      <circle cx="11" cy="11" r="8" />
                      <line x1="21" y1="21" x2="16.65" y2="16.65" />
                    </svg>
                    <span>Search</span>
                  </button>

                  {!isUnregistered && (
                    <>
                      <button
                        type="button"
                        onClick={() => navigate('/my-bookings')}
                        className={`btn ${isMyBookingsActive ? 'btn-primary' : 'btn-secondary'} nav-link-desktop`}
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '0.45rem',
                          padding: '0.4rem 0.9rem',
                          fontSize: '0.875rem',
                        }}
                      >
                        <svg
                          width="18"
                          height="18"
                          viewBox="0 0 24 24"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="2"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          aria-hidden="true"
                        >
                          <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
                          <line x1="16" y1="2" x2="16" y2="6" />
                          <line x1="8" y1="2" x2="8" y2="6" />
                          <line x1="3" y1="10" x2="21" y2="10" />
                        </svg>
                        <span>My Bookings</span>
                      </button>
                    </>
                  )}
                </>
              )}

              {!isGuideRoute && roleHome && (
                <button
                  type="button"
                  onClick={() => navigate(roleHome.path)}
                  className="btn btn-secondary nav-link-desktop"
                  style={{ padding: '0.4rem 0.9rem', fontSize: '0.875rem' }}
                >
                  {roleHome.label}
                </button>
              )}

              {currentUser && <ProfileMenu user={currentUser} />}
              {!authLoading && (isUnregistered ? (
                <button
                  type="button"
                  onClick={() => navigate('/login')}
                  className="btn btn-secondary"
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '0.45rem',
                    padding: '0.4rem 0.9rem',
                    fontSize: '0.875rem',
                  }}
                >
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" />
                    <polyline points="10 17 15 12 10 7" />
                    <line x1="15" y1="12" x2="3" y2="12" />
                  </svg>
                  <span>Login</span>
                </button>
              ) : (
                <button
                  type="button"
                  onClick={handleLogout}
                  className="btn btn-secondary"
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '0.45rem',
                    padding: '0.4rem 0.9rem',
                    fontSize: '0.875rem',
                  }}
                >
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
                    <polyline points="16 17 21 12 16 7" />
                    <line x1="21" y1="12" x2="9" y2="12" />
                  </svg>
                  <span>Logout</span>
                </button>
              ))}
            </nav>
          </header>

          {isClientOrPublicRoute && !isUnregistered && (
            <nav className="mobile-bottom-nav" aria-label="Mobile Navigation">
              <button
                type="button"
                onClick={() => navigate('/tours')}
                className={`mobile-nav-btn ${isSearchActive ? 'active' : ''}`}
              >
                <svg
                  width="20"
                  height="20"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <circle cx="11" cy="11" r="8" />
                  <line x1="21" y1="21" x2="16.65" y2="16.65" />
                </svg>
                <span>Search</span>
              </button>
              <button
                type="button"
                onClick={() => navigate('/my-bookings')}
                className={`mobile-nav-btn ${isMyBookingsActive ? 'active' : ''}`}
              >
                <svg
                  width="20"
                  height="20"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
                  <line x1="16" y1="2" x2="16" y2="6" />
                  <line x1="8" y1="2" x2="8" y2="6" />
                  <line x1="3" y1="10" x2="21" y2="10" />
                </svg>
                <span>My Bookings</span>
              </button>
              {roleHome && (
                <button
                  type="button"
                  onClick={() => navigate(roleHome.path)}
                  className="mobile-nav-btn"
                >
                  <svg
                    width="20"
                    height="20"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <rect x="3" y="3" width="7" height="7" />
                    <rect x="14" y="3" width="7" height="7" />
                    <rect x="3" y="14" width="7" height="7" />
                    <rect x="14" y="14" width="7" height="7" />
                  </svg>
                  <span>{roleHome.label}</span>
                </button>
              )}
            </nav>
          )}
        </>
      )}

      {isBackofficeRoute && (
        <div className="backoffice-top-bar">
          {currentUser && <ProfileMenu user={currentUser} />}
          {!authLoading && (
            <button
              type="button"
              onClick={isUnregistered ? () => navigate('/login') : handleLogout}
              className="btn btn-secondary"
              style={{ padding: '0.4rem 0.9rem', fontSize: '0.875rem' }}
            >
              {isUnregistered ? 'Login' : 'Logout'}
            </button>
          )}
        </div>
      )}

      {logoutError && (
        <div className="error-banner" role="alert" style={{ margin: '1rem 1.5rem 0' }}>
          {logoutError}
        </div>
      )}

      <main
        className={isClientOrPublicRoute && !isUnregistered ? 'regular-user-main' : ''}
        style={{ flex: 1 }}
      >
        {renderRoute()}
      </main>
    </div>
  );
}

export default App;