import React from 'react';
import { AlertCircle, Inbox, X } from 'lucide-react';

export function SkeletonRows({ count = 4, height = 44 }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="skeleton" style={{ height, width: '100%' }} />
      ))}
    </div>
  );
}

export function EmptyState({ icon: Icon = Inbox, title, description, action }) {
  return (
    <div style={{ textAlign: 'center', padding: '44px 20px', color: 'var(--text-muted)' }}>
      <div
        style={{
          width: 52,
          height: 52,
          borderRadius: 14,
          background: 'var(--bg-subtle)',
          border: '1px solid var(--border-color)',
          display: 'inline-flex',
          alignItems: 'center',
          justifyContent: 'center',
          marginBottom: 12,
        }}
      >
        <Icon size={24} />
      </div>
      <h4 style={{ color: 'var(--text-primary)', fontWeight: 600, marginBottom: 4 }}>{title}</h4>
      <p style={{ fontSize: '0.88rem', maxWidth: 420, margin: '0 auto 14px' }}>{description}</p>
      {action}
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  return (
    <div
      className="card"
      style={{
        borderColor: 'rgba(239, 68, 68, 0.3)',
        background: 'var(--danger-soft)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: 12,
        flexWrap: 'wrap',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 10, color: 'var(--danger)' }}>
        <AlertCircle size={20} />
        <span style={{ fontWeight: 500 }}>{message || 'Something went wrong loading data.'}</span>
      </div>
      {onRetry && (
        <button className="btn btn-secondary btn-sm" onClick={onRetry}>
          Retry
        </button>
      )}
    </div>
  );
}

export function StatusBadge({ value }) {
  const v = String(value || '').toUpperCase();
  let cls = 'badge-neutral';
  if (['ACTIVE', 'APPROVED', 'PUBLISHED', 'FILLED', 'COMPLETED', 'OPTIMAL', 'ON_TIME'].includes(v)) {
    cls = 'badge-success';
  } else if (['PENDING', 'PENDING_APPROVAL', 'PARTIAL', 'CHECKED_IN', 'ON_LEAVE', 'FEASIBLE'].includes(v)) {
    cls = 'badge-warning';
  } else if (['REJECTED', 'CANCELLED', 'INACTIVE', 'TERMINATED', 'INFEASIBLE', 'ABSENT'].includes(v)) {
    cls = 'badge-danger';
  } else if (['AI_OPTIMIZED', 'ASSIGNED', 'DRAFT', 'OPEN', 'SWAP'].includes(v)) {
    cls = 'badge-accent';
  }
  return <span className={`badge ${cls}`}>{v.replace(/_/g, ' ')}</span>;
}

export function Modal({ title, onClose, children, maxWidth = 640 }) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" style={{ maxWidth }} onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 16 }}>
          <h3 style={{ fontSize: '1.15rem', fontWeight: 700 }}>{title}</h3>
          <button className="icon-btn" onClick={onClose} aria-label="Close modal">
            <X size={18} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}
