import React, { useCallback, useEffect, useState } from 'react';
import { Check, Plus, Repeat, X } from 'lucide-react';
import { employeeApi, getErrorMessage, schedulingApi, swapApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, Modal, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

export default function ShiftSwapsPage() {
  const { user, liveTick } = useAuth();
  const { showToast } = useToast();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const hasEmployeeProfile = Boolean(user?.employeeId);

  const [swaps, setSwaps] = useState([]);
  const [myRoster, setMyRoster] = useState([]);
  const [colleagues, setColleagues] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [showModal, setShowModal] = useState(false);
  const [form, setForm] = useState({
    requesterAssignmentId: '',
    targetEmployeeId: '',
    reason: '',
  });

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await swapApi.list();
      setSwaps(list);
      if (hasEmployeeProfile) {
        const today = new Date().toISOString().slice(0, 10);
        const end = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
        const [roster, cols] = await Promise.all([
          schedulingApi.roster({ startDate: today, endDate: end }),
          employeeApi.colleagues(),
        ]);
        setMyRoster(roster.filter((r) => r.status !== 'COMPLETED' && r.status !== 'CANCELLED'));
        setColleagues(cols);
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [hasEmployeeProfile]);

  useEffect(() => {
    loadData();
  }, [loadData, liveTick]);

  const openModal = () => {
    setForm({
      requesterAssignmentId: myRoster[0]?.assignmentId ? String(myRoster[0].assignmentId) : '',
      targetEmployeeId: colleagues[0]?.id ? String(colleagues[0].id) : '',
      reason: '',
    });
    setShowModal(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    try {
      await swapApi.create({
        requesterAssignmentId: Number(form.requesterAssignmentId),
        targetEmployeeId: Number(form.targetEmployeeId),
        reason: form.reason,
      });
      showToast('Shift swap validated & submitted for manager approval!', 'success');
      setShowModal(false);
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleReview = async (id, approve) => {
    const comment = window.prompt(approve ? 'Approval note (optional):' : 'Rejection reason:') ?? '';
    try {
      if (approve) {
        await swapApi.approve(id, comment);
        showToast('Shift swap approved and roster updated!', 'success');
      } else {
        await swapApi.reject(id, comment);
        showToast('Shift swap rejected.', 'info');
      }
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Shift Swap Requests</h1>
          <p className="page-subtitle">Constraint-validated shift handoffs &amp; swaps with manager approval</p>
        </div>
        {hasEmployeeProfile && (
          <button className="btn btn-primary" onClick={openModal} disabled={myRoster.length === 0 || colleagues.length === 0}>
            <Plus size={18} /> Request Shift Swap
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={loadData} />}

      <div className="card">
        {loading ? (
          <SkeletonRows count={4} />
        ) : swaps.length === 0 ? (
          <EmptyState icon={Repeat} title="No shift swap requests" description="All swap proposals and approval history appear here." />
        ) : (
          <div className="table-wrapper">
            <table className="data-table responsive-table">
              <thead>
                <tr>
                  <th>Requester → Colleague</th>
                  <th>Shift Details</th>
                  <th>Validation &amp; Reason</th>
                  <th>Status</th>
                  {isManagerOrAdmin && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {swaps.map((s) => (
                  <tr key={s.id}>
                    <td data-label="Parties">
                      <div><strong>{s.requesterName}</strong> → <strong>{s.targetName}</strong></div>
                    </td>
                    <td data-label="Shift">
                      <div>{s.requesterShiftName}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                        {s.requesterShiftDate} • {s.requesterShiftStart?.slice(0, 5)} - {s.requesterShiftEnd?.slice(0, 5)}
                      </div>
                    </td>
                    <td data-label="Reason">
                      <div>{s.reason}</div>
                      {s.validationSummary && (
                        <div style={{ fontSize: '0.76rem', color: 'var(--success)', marginTop: 2 }}>{s.validationSummary}</div>
                      )}
                    </td>
                    <td data-label="Status"><StatusBadge value={s.status} /></td>
                    {isManagerOrAdmin && (
                      <td data-label="Actions">
                        {s.status === 'PENDING' ? (
                          <div style={{ display: 'flex', gap: 6, justifyContent: 'flex-end' }}>
                            <button className="btn btn-success btn-sm" onClick={() => handleReview(s.id, true)}>
                              <Check size={14} /> Approve
                            </button>
                            <button className="btn btn-danger btn-sm" onClick={() => handleReview(s.id, false)}>
                              <X size={14} /> Reject
                            </button>
                          </div>
                        ) : (
                          <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Reviewed</span>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {showModal && (
        <Modal title="Request Shift Swap" onClose={() => setShowModal(false)} maxWidth={500}>
          <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-group">
              <label className="form-label">Your Upcoming Shift *</label>
              <select className="form-control" required value={form.requesterAssignmentId} onChange={(e) => setForm({ ...form, requesterAssignmentId: e.target.value })}>
                {myRoster.map((r) => (
                  <option key={r.assignmentId} value={r.assignmentId}>
                    {r.shiftDate} — {r.shiftName} ({r.startTime.slice(0, 5)} - {r.endTime.slice(0, 5)})
                  </option>
                ))}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Target Department Colleague *</label>
              <select className="form-control" required value={form.targetEmployeeId} onChange={(e) => setForm({ ...form, targetEmployeeId: e.target.value })}>
                {colleagues.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.fullName} ({c.designation}) {c.skills?.length ? `[${c.skills.join(', ')}]` : ''}
                  </option>
                ))}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Reason *</label>
              <textarea rows={3} className="form-control" required value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} placeholder="Explain why you need this swap..." />
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setShowModal(false)}>Cancel</button>
              <button type="submit" className="btn btn-primary">Validate &amp; Submit</button>
            </div>
          </form>
        </Modal>
      )}
    </>
  );
}
