import { useEffect, useRef, useState } from 'react';

const ROLE_LABELS = {
  client: 'Regular User',
  admin: 'Admin',
  organizer: 'Organizer',
  guide: 'Guide',
  manager: 'Agency Manager',
};

function ProfileMenu({ user }) {
  const [open, setOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;

    const handlePointerDown = (event) => {
      if (!menuRef.current?.contains(event.target)) setOpen(false);
    };
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') setOpen(false);
    };

    document.addEventListener('pointerdown', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const roleLabel = ROLE_LABELS[user.role] || 'Unknown role';
  const fullName = [user.firstName, user.lastName].filter(Boolean).join(' ');
  const initial = (fullName || user.email).charAt(0).toUpperCase();

  return (
    <div className="profile-menu" ref={menuRef}>
      <button
        type="button"
        className="profile-menu-trigger"
        aria-label={`Profile: ${user.email}, ${roleLabel}`}
        aria-expanded={open}
        aria-controls="profile-menu-popup"
        onClick={() => setOpen((prev) => !prev)}
      >
        <span className="profile-avatar" aria-hidden="true">{initial}</span>
        <span className="profile-menu-email">{user.email}</span>
        <span className="profile-role-badge">{roleLabel}</span>
      </button>

      {open && (
        <div id="profile-menu-popup" className="profile-menu-popup" role="region" aria-label="Profile">
          <h2 className="profile-menu-title">Profile</h2>
          <dl className="profile-menu-details">
            {fullName && (
              <div>
                <dt>Name</dt>
                <dd>{fullName}</dd>
              </div>
            )}
            <div>
              <dt>Email</dt>
              <dd>{user.email}</dd>
            </div>
            <div>
              <dt>Role</dt>
              <dd>{roleLabel}</dd>
            </div>
          </dl>
        </div>
      )}
    </div>
  );
}

export default ProfileMenu;
