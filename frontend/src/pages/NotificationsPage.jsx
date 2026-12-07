import React, { useCallback, useEffect, useState } from 'react';
import { Bell, CheckCheck } from 'lucide-react';
import { getErrorMessage, notificationApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

export default function NotificationsPage() {
  const { liveTick } = useAuth();
  const { showToast } = useToast();
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await notificationApi.list();
      setItems(list);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications, liveTick]);

  const markRead = async (id) => {
    try {
      await notificationApi.markRead(id);
      setItems((prev) => prev.map((n) => (n.id === id ? { ...n, isRead: true } : n)));
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const markAll = async () => {
    try {
      await notificationApi.markAllRead();
      setItems((prev) => prev.map((n) => ({ ...n, isRead: true })));
      showToast('All notifications marked as read.', 'success');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Notifications</h1>
          <p className="page-subtitle">Real-time shift assignments, schedule publishes, leave &amp; swap updates</p>
        </div>
        {items.some((i) => !i.isRead) && (
          <button className="btn btn-secondary" onClick={markAll}>
            <CheckCheck size={16} /> Mark All Read
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={loadNotifications} />}

      <div className="card">
        {loading ? (
          <SkeletonRows count={4} />
        ) : items.length === 0 ? (
          <EmptyState icon={Bell} title="No notifications yet" description="Real-time alerts about your shifts, leaves, and swaps will appear here." />
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {items.map((n) => (
              <div
                key={n.id}
                style={{
                  padding: 14,
                  borderRadius: 10,
                  border: '1px solid var(--border-color)',
                  background: n.isRead ? 'var(--bg-surface)' : 'var(--accent-soft)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 12,
                  flexWrap: 'wrap',
                }}
              >
                <div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 4 }}>
                    <strong>{n.title}</strong>
                    <StatusBadge value={n.notificationType} />
                    {!n.isRead && <span className="badge badge-danger">NEW</span>}
                  </div>
                  <div style={{ fontSize: '0.88rem', color: 'var(--text-secondary)' }}>{n.message}</div>
                  <div style={{ fontSize: '0.76rem', color: 'var(--text-muted)', marginTop: 4 }}>
                    {n.createdAt ? n.createdAt.replace('T', ' ').slice(0, 19) : ''}
                  </div>
                </div>
                {!n.isRead && (
                  <button className="btn btn-secondary btn-sm" onClick={() => markRead(n.id)}>
                    Mark Read
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </>
  );
}
