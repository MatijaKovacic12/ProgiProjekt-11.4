export const ROLE_HOME = {
  admin: { path: '/admin', label: 'Admin Panel' },
  organizer: { path: '/organizer', label: 'Guide Assignments' },
  guide: { path: '/guide-dashboard', label: 'My Schedule' },
  manager: { path: '/agency-manager', label: 'Agency Dashboard' },
};

export const ROUTE_ROLES = {
  '/admin': 'admin',
  '/organizer': 'organizer',
  '/guide-dashboard': 'guide',
  '/agency-manager': 'manager',
  '/dashboard': 'manager',
};
