import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Bell,
  CalendarDays,
  Clock,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  PlaneTakeoff,
  Repeat,
  Settings,
  Sparkles,
  Sun,
  UserCircle,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { notificationApi } from '../api/client';

export default function Layout() {
  const { user, logout, liveTick } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const isAdmin = user?.role === 'ADMIN';

  useEffect(() => {
    if (!user) return;
    notificationApi
      .unreadCount()
      .then((res) => setUnreadCount(res.count || 0))
      .catch(() => {});
  }, [user, liveTick]);

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  const navItems = [
    { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard, show: true },
    { to: '/roster', label: 'Shifts & Roster', icon: CalendarDays, show: true },
    { to: '/ai-scheduler', label: 'AI Auto-Scheduler', icon: Sparkles, show: isManagerOrAdmin },
    { to: '/employees', label: 'Employees', icon: Users, show: isManagerOrAdmin },
    { to: '/leaves', label: 'Leave Management', icon: PlaneTakeoff, show: true },
    { to: '/swaps', label: 'Shift Swaps', icon: Repeat, show: true },
    { to: '/attendance', label: 'Attendance', icon: Clock, show: true },
    { to: '/notifications', label: 'Notifications', icon: Bell, show: true },
    { to: '/settings', label: 'Dept & AI Rules', icon: Settings, show: isManagerOrAdmin },
    { to: '/profile', label: 'My Profile', icon: UserCircle, show: true },
  ];

  const initials = (user?.fullName || 'U')
    .split(' ')
    .map((p) => p[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  return (
    <div className="app-shell">
      <div
        className={`sidebar-overlay ${sidebarOpen ? 'open' : ''}`}
        onClick={() => setSidebarOpen(false)}
      />

      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="sidebar-brand">
          <div className="brand-logo">SF</div>
          <div style={{ flex: 1 }}>
            <div className="brand-title">ShiftFlow AI</div>
            <div className="brand-subtitle">Enterprise Workforce OS</div>
          </div>
          <button
            className="mobile-menu-btn"
            style={{ borderColor: 'rgba(255,255,255,0.15)', color: '#fff' }}
            onClick={() => setSidebarOpen(false)}
            aria-label="Close navigation"
          >
            <X size={18} />
          </button>
        </div>

        <nav className="sidebar-nav">
          <div className="nav-section-label">Operations</div>
          {navItems
            .filter((item) => item.show)
            .map((item) => {
              const Icon = item.icon;
              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  onClick={() => setSidebarOpen(false)}
                  className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
                >
                  <Icon size={18} />
                  <span>{item.label}</span>
                  {item.to === '/notifications' && unreadCount > 0 && (
                    <span
                      style={{
                        marginLeft: 'auto',
                        background: 'var(--danger)',
                        color: '#fff',
                        fontSize: '0.7rem',
                        padding: '1px 7px',
                        borderRadius: 999,
                        fontWeight: 700,
                      }}
                    >
                      {unreadCount}
                    </span>
                  )}
                </NavLink>
              );
            })}
        </nav>

        <div style={{ padding: 14, borderTop: '1px solid rgba(255,255,255,0.08)' }}>
          <div style={{ fontSize: '0.78rem', color: '#94a3b8', marginBottom: 8 }}>
            Signed in as <strong style={{ color: '#fff' }}>{user?.role}</strong>
            {!isAdmin && user?.departmentName ? ` • ${user.departmentName}` : ''}
          </div>
          <button
            className="btn btn-secondary btn-sm"
            style={{ width: '100%', background: 'rgba(255,255,255,0.08)', color: '#fff', borderColor: 'rgba(255,255,255,0.12)' }}
            onClick={handleLogout}
          >
            <LogOut size={16} />
            Sign Out
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button
              className="mobile-menu-btn"
              onClick={() => setSidebarOpen(true)}
              aria-label="Open navigation"
            >
              <Menu size={20} />
            </button>
            <div>
              <div style={{ fontWeight: 600, fontSize: '0.95rem' }}>{user?.departmentName || 'Company Wide'}</div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                Real-time OR-Tools Scheduling &amp; Live Roster
              </div>
            </div>
          </div>

          <div className="topbar-right">
            <button className="icon-btn" onClick={toggleTheme} title="Toggle light/dark theme" aria-label="Toggle theme">
              {theme === 'light' ? <Moon size={18} /> : <Sun size={18} />}
            </button>

            <button
              className="icon-btn"
              onClick={() => navigate('/notifications')}
              title="Notifications"
              aria-label="Notifications"
            >
              <Bell size={18} />
              {unreadCount > 0 && <span className="notif-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>}
            </button>

            <div className="user-pill" onClick={() => navigate('/profile')} style={{ cursor: 'pointer' }}>
              <div className="avatar-circle">{initials}</div>
              <div style={{ lineHeight: 1.2 }}>
                <div style={{ fontSize: '0.82rem', fontWeight: 600 }}>{user?.fullName}</div>
                <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{user?.role}</div>
              </div>
            </div>
          </div>
        </header>

        <main className="page-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
