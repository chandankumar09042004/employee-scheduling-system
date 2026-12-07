import React, { useCallback, useEffect, useState } from 'react';
import { Calendar, Check, Plus, X } from 'lucide-react';
import { getErrorMessage, leaveApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, Modal, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

export default function LeavesPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const hasEmployeeProfile = Boolean(user?.employeeId);

  const [tab, setTab] = useState(isManagerOrAdmin && !hasEmployeeProfile ? 'team' : 'my');
  const [myLeaves, setMyLeaves] = useState([]);
  const [balances, setBalances] = useState([]);
  const [teamLeaves, setTeamLeaves] = useState([]);
  const [calendarLeaves, setCalendarLeaves] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [showApply, setShowApply] = useState(false);
  const [form, setForm] = useState({
    leaveType: 'CASUAL',
    startDate: new Date().toISOString().slice(0, 10),
    endDate: new Date().toISOString().slice(0, 10),
    reason: '',
  });

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const cal = await leaveApi.calendar({});
      setCalendarLeaves(cal);
      if (hasEmployeeProfile) {
        const [mine, bal] = await Promise.all([leaveApi.my(), leaveApi.balances()]);
        setMyLeaves(mine);
        setBalances(bal);
      }
      if (isManagerOrAdmin) {
        const team = await leaveApi.list();
        setTeamLeaves(team);
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [hasEmployeeProfile, isManagerOrAdmin]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleApply = async (e) => {
    e.preventDefault();
    try {
      await leaveApi.apply(form);
      showToast('Leave request submitted!', 'success');
      setShowApply(false);
      setForm({ ...form, reason: '' });
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleReview = async (id, approve) => {
    const comment = window.prompt(approve ? 'Optional approval comment:' : 'Reason for rejection:') ?? '';
    try {
      if (approve) {
        await leaveApi.approve(id, comment);
        showToast('Leave request approved.', 'success');
      } else {
        await leaveApi.reject(id, comment);
        showToast('Leave request rejected.', 'info');
      }
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleCancel = async (id) => {
    try {
      await leaveApi.cancel(id);
      showToast('Leave request cancelled.', 'info');
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Leave Management</h1>
          <p className="page-subtitle">Apply for leave, track balances, and manage approvals (auto-synced with AI Scheduler)</p>
        </div>
        {hasEmployeeProfile && (
          <button className="btn btn-primary" onClick={() => setShowApply(true)}>
            <Plus size={18} /> Apply for Leave
          </button>
        )}
      </div>

      {hasEmployeeProfile && balances.length > 0 && (
        <div className="kpi-grid">
          {balances.map((b) => (
            <div key={b.id} className="kpi-card">
              <div>
                <div className="kpi-label">{b.leaveType} LEAVE</div>
                <div className="kpi-value">{b.remainingDays}d</div>
                <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                  Used {b.usedDays}d • Pending {b.pendingDays}d / {b.totalDays}d
                </div>
              </div>
            </div>
          ))}
        </div>
      )}

      <div className="card">
        <div className="tabs" style={{ marginBottom: 16 }}>
          {hasEmployeeProfile && (
            <button className={`tab-btn ${tab === 'my' ? 'active' : ''}`} onClick={() => setTab('my')}>
              My Leave History
            </button>
          )}
          {isManagerOrAdmin && (
            <button className={`tab-btn ${tab === 'team' ? 'active' : ''}`} onClick={() => setTab('team')}>
              Team Approval Queue
            </button>
          )}
          <button className={`tab-btn ${tab === 'calendar' ? 'active' : ''}`} onClick={() => setTab('calendar')}>
            Leave Calendar
          </button>
        </div>

        {error && <ErrorState message={error} onRetry={loadData} />}

        {loading ? (
          <SkeletonRows count={4} />
        ) : tab === 'my' ? (
          myLeaves.length === 0 ? (
            <EmptyState title="No leave requests" description="Submit a leave request whenever you need time off." />
          ) : (
            <div className="table-wrapper">
              <table className="data-table responsive-table">
                <thead>
                  <tr>
                    <th>Type</th>
                    <th>Dates</th>
                    <th>Days</th>
                    <th>Reason</th>
                    <th>Status</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {myLeaves.map((lr) => (
                    <tr key={lr.id}>
                      <td data-label="Type"><strong>{lr.leaveType}</strong></td>
                      <td data-label="Dates">{lr.startDate} → {lr.endDate}</td>
                      <td data-label="Days">{lr.totalDays}</td>
                      <td data-label="Reason">{lr.reason}</td>
                      <td data-label="Status"><StatusBadge value={lr.status} /></td>
                      <td data-label="Action">
                        {lr.status === 'PENDING' && (
                          <button className="btn btn-secondary btn-sm" onClick={() => handleCancel(lr.id)}>
                            Cancel
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        ) : tab === 'team' ? (
          teamLeaves.length === 0 ? (
            <EmptyState title="No leave requests to review" description="All team leave requests have been processed." />
          ) : (
            <div className="table-wrapper">
              <table className="data-table responsive-table">
                <thead>
                  <tr>
                    <th>Employee</th>
                    <th>Type</th>
                    <th>Dates</th>
                    <th>Days</th>
                    <th>Reason</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {teamLeaves.map((lr) => (
                    <tr key={lr.id}>
                      <td data-label="Employee">
                        <div style={{ fontWeight: 600 }}>{lr.employeeName}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>{lr.departmentName}</div>
                      </td>
                      <td data-label="Type">{lr.leaveType}</td>
                      <td data-label="Dates">{lr.startDate} → {lr.endDate}</td>
                      <td data-label="Days">{lr.totalDays}</td>
                      <td data-label="Reason">{lr.reason}</td>
                      <td data-label="Status"><StatusBadge value={lr.status} /></td>
                      <td data-label="Actions">
                        {lr.status === 'PENDING' ? (
                          <div style={{ display: 'flex', gap: 6, justifyContent: 'flex-end' }}>
                            <button className="btn btn-success btn-sm" onClick={() => handleReview(lr.id, true)} title="Approve">
                              <Check size={14} /> Approve
                            </button>
                            <button className="btn btn-danger btn-sm" onClick={() => handleReview(lr.id, false)} title="Reject">
                              <X size={14} /> Reject
                            </button>
                          </div>
                        ) : (
                          <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>{lr.reviewComment || 'Reviewed'}</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        ) : calendarLeaves.length === 0 ? (
          <EmptyState icon={Calendar} title="No approved leaves in range" description="Approved leaves appear here so managers can plan shift coverage." />
        ) : (
          <div className="table-wrapper">
            <table className="data-table responsive-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Department</th>
                  <th>Leave Type</th>
                  <th>From</th>
                  <th>To</th>
                </tr>
              </thead>
              <tbody>
                {calendarLeaves.map((lr) => (
                  <tr key={lr.id}>
                    <td data-label="Employee"><strong>{lr.employeeName}</strong></td>
                    <td data-label="Department">{lr.departmentName}</td>
                    <td data-label="Type">{lr.leaveType}</td>
                    <td data-label="From">{lr.startDate}</td>
                    <td data-label="To">{lr.endDate}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {showApply && (
        <Modal title="Apply for Leave" onClose={() => setShowApply(false)} maxWidth={480}>
          <form onSubmit={handleApply} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-group">
              <label className="form-label">Leave Type *</label>
              <select className="form-control" value={form.leaveType} onChange={(e) => setForm({ ...form, leaveType: e.target.value })}>
                <option value="CASUAL">Casual Leave</option>
                <option value="SICK">Sick Leave</option>
                <option value="EARNED">Earned Leave</option>
                <option value="UNPAID">Unpaid Leave</option>
              </select>
            </div>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Start Date *</label>
                <input type="date" className="form-control" required value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">End Date *</label>
                <input type="date" className="form-control" required value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
              </div>
            </div>
            <div className="form-group">
              <label className="form-label">Reason *</label>
              <textarea rows={3} className="form-control" required value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} placeholder="Provide reason for leave..." />
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setShowApply(false)}>Cancel</button>
              <button type="submit" className="btn btn-primary">Submit Request</button>
            </div>
          </form>
        </Modal>
      )}
    </>
  );
}
