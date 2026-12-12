import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, CheckCircle2, Cpu, RefreshCw, Send, Sparkles } from 'lucide-react';
import { departmentApi, getErrorMessage, schedulingApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

export default function AiSchedulerPage() {
  const { user } = useAuth();
  const { showToast, confirm } = useToast();

  const [departments, setDepartments] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [selectedPeriod, setSelectedPeriod] = useState(null);
  const [loading, setLoading] = useState(true);
  const [generating, setGenerating] = useState(false);
  const [acting, setActing] = useState(false);
  const [error, setError] = useState('');

  const today = new Date().toISOString().slice(0, 10);
  const nextWeek = new Date(Date.now() + 6 * 86400000).toISOString().slice(0, 10);

  const [form, setForm] = useState({
    periodName: 'Weekly AI Optimized Roster',
    departmentId: '',
    startDate: today,
    endDate: nextWeek,
  });

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [depts, periodList] = await Promise.all([departmentApi.list(), schedulingApi.periods()]);
      setDepartments(depts);
      setPeriods(periodList);
      if (!form.departmentId && depts.length > 0) {
        const defId = user?.role === 'ADMIN' ? String(depts[0].id) : String(user?.departmentId || depts[0].id);
        setForm((prev) => ({ ...prev, departmentId: defId }));
      }
      if (periodList.length > 0 && !selectedPeriod) {
        setSelectedPeriod(periodList[0]);
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [user, form.departmentId, selectedPeriod]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const handleGenerate = async (e) => {
    e.preventDefault();
    setGenerating(true);
    setError('');
    try {
      const res = await schedulingApi.generate({
        periodName: form.periodName,
        departmentId: form.departmentId ? Number(form.departmentId) : null,
        startDate: form.startDate,
        endDate: form.endDate,
        timeLimitSeconds: 10.0,
      });
      setSelectedPeriod(res);
      setPeriods((prev) => [res, ...prev]);
      if (res.diagnostics?.length > 0) {
        showToast('No feasible roster under current constraints — inspect diagnostics below.', 'warning', 'Solver Diagnostics');
      } else {
        showToast('AI roster generated! Preview and approve to save to MySQL.', 'success');
      }
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setGenerating(false);
    }
  };

  const handleRegenerate = async () => {
    if (!selectedPeriod) return;
    setGenerating(true);
    try {
      const res = await schedulingApi.generate({
        periodName: `${selectedPeriod.name} (Regenerated)`,
        departmentId: selectedPeriod.departmentId || null,
        startDate: selectedPeriod.startDate,
        endDate: selectedPeriod.endDate,
        timeLimitSeconds: 10.0,
      });
      setSelectedPeriod(res);
      setPeriods((prev) => [res, ...prev]);
      showToast('AI roster regenerated!', 'success');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setGenerating(false);
    }
  };

  const handleApprove = async () => {
    if (!selectedPeriod) return;
    const ok = await confirm({
      title: 'Approve AI Roster',
      message: 'Validate all hard constraints and persist the AI-generated shift assignments into MySQL?',
      confirmText: 'Approve & Save',
    });
    if (!ok) return;
    setActing(true);
    try {
      const updated = await schedulingApi.approvePeriod(selectedPeriod.id, 'Approved by manager/admin');
      setSelectedPeriod(updated);
      setPeriods((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
      showToast('Roster validated and saved to MySQL!', 'success');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setActing(false);
    }
  };

  const handlePublish = async () => {
    if (!selectedPeriod) return;
    const ok = await confirm({
      title: 'Publish Roster to Employees',
      message: 'Publish this schedule live and send real-time notifications to all assigned employees?',
      confirmText: 'Publish Now',
    });
    if (!ok) return;
    setActing(true);
    try {
      const updated = await schedulingApi.publishPeriod(selectedPeriod.id, 'Published live');
      setSelectedPeriod(updated);
      setPeriods((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
      showToast('Schedule published and employees notified in real time!', 'success');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setActing(false);
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">AI Auto-Scheduling Studio</h1>
          <p className="page-subtitle">Google OR-Tools CP-SAT constraint optimization with fairness, leave awareness &amp; diagnostics</p>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Cpu size={18} color="var(--accent)" /> Generate Optimized Schedule
          </h3>
        </div>
        <form onSubmit={handleGenerate} className="form-grid" style={{ alignItems: 'end' }}>
          <div className="form-group">
            <label className="form-label">Schedule Period Name</label>
            <input className="form-control" required value={form.periodName} onChange={(e) => setForm({ ...form, periodName: e.target.value })} />
          </div>
          <div className="form-group">
            <label className="form-label">Department</label>
            <select
              className="form-control"
              disabled={user?.role !== 'ADMIN'}
              value={form.departmentId}
              onChange={(e) => setForm({ ...form, departmentId: e.target.value })}
            >
              {user?.role === 'ADMIN' && <option value="">All Departments</option>}
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
          <div className="form-group">
            <label className="form-label">Start Date</label>
            <input type="date" className="form-control" required value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
          </div>
          <div className="form-group">
            <label className="form-label">End Date</label>
            <input type="date" className="form-control" required value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
          </div>
          <button type="submit" className="btn btn-primary" disabled={generating}>
            <Sparkles size={16} /> {generating ? 'Solving with OR-Tools...' : 'Generate AI Roster'}
          </button>
        </form>
      </div>

      {error && <ErrorState message={error} onRetry={loadAll} />}

      {loading ? (
        <SkeletonRows count={4} />
      ) : (
        <div className="grid-2" style={{ gridTemplateColumns: '320px 1fr' }}>
          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Generated Periods</h3>
            </div>
            {periods.length === 0 ? (
              <EmptyState title="No AI rosters yet" description="Run the OR-Tools solver above to generate a schedule preview." />
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                {periods.map((p) => (
                  <button
                    key={p.id}
                    onClick={() => setSelectedPeriod(p)}
                    style={{
                      textAlign: 'left',
                      padding: 12,
                      borderRadius: 10,
                      border: selectedPeriod?.id === p.id ? '2px solid var(--accent)' : '1px solid var(--border-color)',
                      background: selectedPeriod?.id === p.id ? 'var(--accent-soft)' : 'var(--bg-subtle)',
                      cursor: 'pointer',
                      color: 'var(--text-primary)',
                    }}
                  >
                    <div style={{ fontWeight: 600, fontSize: '0.9rem', marginBottom: 4 }}>{p.name}</div>
                    <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', marginBottom: 6 }}>
                      {p.startDate} → {p.endDate}
                    </div>
                    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                      <StatusBadge value={p.status} />
                      <StatusBadge value={p.solverStatus} />
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="card">
            {!selectedPeriod ? (
              <EmptyState title="Select a schedule period" description="Choose a generated period on the left to inspect assignments, fairness, and approval controls." />
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: 12 }}>
                  <div>
                    <h3 style={{ fontSize: '1.2rem', fontWeight: 700 }}>{selectedPeriod.name}</h3>
                    <div style={{ fontSize: '0.86rem', color: 'var(--text-muted)' }}>
                      {selectedPeriod.departmentName} • {selectedPeriod.startDate} to {selectedPeriod.endDate}
                      {selectedPeriod.optimizationScore !== null && ` • Solver Score: ${selectedPeriod.optimizationScore}`}
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    {selectedPeriod.status !== 'PUBLISHED' && (
                      <button className="btn btn-secondary" disabled={generating || acting} onClick={handleRegenerate}>
                        <RefreshCw size={16} /> Regenerate
                      </button>
                    )}
                    {selectedPeriod.status === 'PENDING_APPROVAL' && (
                      <button className="btn btn-success" disabled={acting} onClick={handleApprove}>
                        <CheckCircle2 size={16} /> Approve &amp; Save
                      </button>
                    )}
                    {(selectedPeriod.status === 'PENDING_APPROVAL' || selectedPeriod.status === 'APPROVED') && (
                      <button className="btn btn-primary" disabled={acting} onClick={handlePublish}>
                        <Send size={16} /> Publish Roster
                      </button>
                    )}
                  </div>
                </div>

                {selectedPeriod.summary && (
                  <div style={{ padding: 12, borderRadius: 8, background: 'var(--bg-subtle)', border: '1px solid var(--border-color)', fontSize: '0.88rem' }}>
                    {selectedPeriod.summary}
                  </div>
                )}

                {selectedPeriod.diagnostics?.length > 0 && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <h4 style={{ color: 'var(--danger)', display: 'flex', alignItems: 'center', gap: 6 }}>
                      <AlertTriangle size={16} /> Constraint Conflict Report
                    </h4>
                    {selectedPeriod.diagnostics.map((d, idx) => (
                      <div key={idx} style={{ padding: 10, borderRadius: 8, background: 'var(--danger-soft)', color: 'var(--danger)', fontSize: '0.85rem' }}>
                        <strong>{d.code}:</strong> {d.message}
                      </div>
                    ))}
                  </div>
                )}

                {selectedPeriod.fairnessMetrics?.length > 0 && (
                  <div>
                    <h4 style={{ marginBottom: 8 }}>Fairness &amp; Workload Balance</h4>
                    <div className="table-wrapper">
                      <table className="data-table responsive-table">
                        <thead>
                          <tr>
                            <th>Employee</th>
                            <th>Assigned Shifts</th>
                            <th>Total Hours</th>
                            <th>Night Shifts</th>
                            <th>Preferences Matched</th>
                          </tr>
                        </thead>
                        <tbody>
                          {selectedPeriod.fairnessMetrics.map((m) => (
                            <tr key={m.employee_id}>
                              <td data-label="Employee"><strong>{m.full_name}</strong></td>
                              <td data-label="Shifts">{m.assigned_shifts}</td>
                              <td data-label="Hours">{m.assigned_hours}h</td>
                              <td data-label="Night Shifts">{m.night_shifts}</td>
                              <td data-label="Pref Matched">{m.preferences_matched}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                )}

                {selectedPeriod.draftAssignments?.length > 0 && (
                  <div>
                    <h4 style={{ marginBottom: 8 }}>
                      Roster Assignments ({selectedPeriod.draftAssignments.length})
                    </h4>
                    <div className="table-wrapper">
                      <table className="data-table responsive-table">
                        <thead>
                          <tr>
                            <th>Date</th>
                            <th>Shift</th>
                            <th>Timing</th>
                            <th>Assigned Employee</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          {selectedPeriod.draftAssignments.map((a, idx) => (
                            <tr key={a.assignmentId || `${a.shiftId}-${a.employeeId}-${idx}`}>
                              <td data-label="Date">{a.shiftDate}</td>
                              <td data-label="Shift"><strong>{a.shiftName}</strong> <StatusBadge value={a.shiftType} /></td>
                              <td data-label="Timing">{a.startTime.slice(0, 5)} - {a.endTime.slice(0, 5)}</td>
                              <td data-label="Employee">{a.employeeName}</td>
                              <td data-label="Status"><StatusBadge value={a.status} /></td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}
    </>
  );
}
