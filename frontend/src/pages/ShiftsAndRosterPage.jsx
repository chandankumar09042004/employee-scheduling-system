import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Calendar, Plus, Trash2, UserPlus, X } from 'lucide-react';
import { departmentApi, employeeApi, getErrorMessage, schedulingApi, shiftApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, Modal, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

const emptyShiftForm = (deptId = '') => ({
  shiftName: '',
  shiftType: 'MORNING',
  departmentId: deptId,
  shiftDate: new Date().toISOString().slice(0, 10),
  startTime: '08:00',
  endTime: '16:00',
  crossesMidnight: false,
  breakDurationMinutes: 30,
  requiredEmployees: 1,
  requiredSkillsText: '',
  notes: '',
});

export default function ShiftsAndRosterPage() {
  const { user, liveTick } = useAuth();
  const { showToast, confirm } = useToast();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [viewMode, setViewMode] = useState('calendar'); // calendar | daily | weekly | monthly | shifts
  const [selectedDate, setSelectedDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [deptFilter, setDeptFilter] = useState('');
  const [empFilter, setEmpFilter] = useState('');

  const [roster, setRoster] = useState([]);
  const [shifts, setShifts] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [shiftModal, setShiftModal] = useState(null);
  const [editingShiftId, setEditingShiftId] = useState(null);
  const [shiftForm, setShiftForm] = useState(emptyShiftForm());

  const [assignTargetShift, setAssignTargetShift] = useState(null);
  const [assignEmpId, setAssignEmpId] = useState('');
  const [conflictCheck, setConflictCheck] = useState(null);

  const dateRange = useMemo(() => {
    const base = new Date(`${selectedDate}T00:00:00`);
    if (viewMode === 'daily') {
      return { startDate: selectedDate, endDate: selectedDate };
    }
    if (viewMode === 'weekly') {
      const day = base.getDay();
      const diffToMon = (day === 0 ? -6 : 1 - day);
      const start = new Date(base);
      start.setDate(base.getDate() + diffToMon);
      const end = new Date(start);
      end.setDate(start.getDate() + 6);
      return { startDate: start.toISOString().slice(0, 10), endDate: end.toISOString().slice(0, 10) };
    }
    const start = new Date(base.getFullYear(), base.getMonth(), 1);
    const end = new Date(base.getFullYear(), base.getMonth() + 1, 0);
    return { startDate: start.toISOString().slice(0, 10), endDate: end.toISOString().slice(0, 10) };
  }, [selectedDate, viewMode]);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const params = {
        startDate: dateRange.startDate,
        endDate: dateRange.endDate,
        departmentId: deptFilter || undefined,
        employeeId: empFilter || undefined,
      };
      const rosterData = await schedulingApi.roster(params);
      setRoster(rosterData);

      if (isManagerOrAdmin) {
        const [shiftList, deptList, empPage] = await Promise.all([
          shiftApi.list({ startDate: dateRange.startDate, endDate: dateRange.endDate, departmentId: deptFilter || undefined }),
          departmentApi.list(),
          employeeApi.search({ size: 100, status: 'ACTIVE' }),
        ]);
        setShifts(shiftList);
        setDepartments(deptList);
        setEmployees(empPage.content || []);
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [dateRange, deptFilter, empFilter, isManagerOrAdmin]);

  useEffect(() => {
    loadData();
  }, [loadData, liveTick]);

  const openCreateShift = () => {
    const defDept = user?.role === 'ADMIN' ? String(departments[0]?.id || '') : String(user?.departmentId || '');
    setShiftForm(emptyShiftForm(defDept));
    setEditingShiftId(null);
    setShiftModal('create');
  };

  const openEditShift = (s) => {
    setShiftForm({
      shiftName: s.shiftName,
      shiftType: s.shiftType,
      departmentId: String(s.departmentId),
      shiftDate: s.shiftDate,
      startTime: s.startTime.slice(0, 5),
      endTime: s.endTime.slice(0, 5),
      crossesMidnight: Boolean(s.crossesMidnight),
      breakDurationMinutes: s.breakDurationMinutes,
      requiredEmployees: s.requiredEmployees,
      requiredSkillsText: (s.requiredSkills || []).join(', '),
      notes: s.notes || '',
    });
    setEditingShiftId(s.id);
    setShiftModal('edit');
  };

  const saveShift = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        shiftName: shiftForm.shiftName,
        shiftType: shiftForm.shiftType,
        departmentId: Number(shiftForm.departmentId),
        shiftDate: shiftForm.shiftDate,
        startTime: `${shiftForm.startTime}:00`,
        endTime: `${shiftForm.endTime}:00`,
        crossesMidnight: shiftForm.crossesMidnight,
        breakDurationMinutes: Number(shiftForm.breakDurationMinutes),
        requiredEmployees: Number(shiftForm.requiredEmployees),
        requiredSkills: shiftForm.requiredSkillsText.split(',').map((x) => x.trim()).filter(Boolean),
        notes: shiftForm.notes,
      };
      if (shiftModal === 'create') {
        await shiftApi.create(payload);
        showToast('Shift created in MySQL!', 'success');
      } else {
        await shiftApi.update(editingShiftId, payload);
        showToast('Shift updated!', 'success');
      }
      setShiftModal(null);
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleDeleteShift = async (shift) => {
    const ok = await confirm({
      title: 'Delete Shift',
      message: `Delete shift "${shift.shiftName}" on ${shift.shiftDate}? All linked assignments will be removed.`,
      confirmText: 'Delete',
      danger: true,
    });
    if (!ok) return;
    try {
      await shiftApi.remove(shift.id);
      showToast('Shift deleted.', 'info');
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const openAssignModal = (shift) => {
    setAssignTargetShift(shift);
    const deptEmps = employees.filter((e) => e.departmentId === shift.departmentId);
    const firstId = deptEmps[0]?.id ? String(deptEmps[0].id) : '';
    setAssignEmpId(firstId);
    setConflictCheck(null);
    if (firstId) {
      shiftApi.checkConflict(shift.id, firstId).then(setConflictCheck).catch(() => {});
    }
  };

  const onSelectAssignEmployee = async (empId) => {
    setAssignEmpId(empId);
    if (assignTargetShift && empId) {
      try {
        const res = await shiftApi.checkConflict(assignTargetShift.id, empId);
        setConflictCheck(res);
      } catch {
        setConflictCheck(null);
      }
    }
  };

  const confirmAssign = async () => {
    try {
      await shiftApi.assign(assignTargetShift.id, { employeeId: Number(assignEmpId) });
      showToast('Employee assigned to shift!', 'success');
      setAssignTargetShift(null);
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleUnassign = async (assignmentId) => {
    try {
      await shiftApi.unassign(assignmentId);
      showToast('Assignment removed.', 'info');
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  // Build calendar cells for current month
  const calendarDays = useMemo(() => {
    const base = new Date(`${selectedDate}T00:00:00`);
    const year = base.getFullYear();
    const month = base.getMonth();
    const firstDay = new Date(year, month, 1);
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const leadBlanks = (firstDay.getDay() + 6) % 7; // Monday first
    const cells = [];
    for (let i = 0; i < leadBlanks; i++) cells.push(null);
    for (let d = 1; d <= daysInMonth; d++) {
      const iso = `${year}-${String(month + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
      cells.push(iso);
    }
    return cells;
  }, [selectedDate]);

  const todayIso = new Date().toISOString().slice(0, 10);

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Shifts &amp; Live Roster</h1>
          <p className="page-subtitle">Interactive calendar, daily/weekly/monthly rosters, and conflict-checked assignments</p>
        </div>
        {isManagerOrAdmin && (
          <button className="btn btn-primary" onClick={openCreateShift}>
            <Plus size={18} /> Create Shift
          </button>
        )}
      </div>

      <div className="card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
          <div className="tabs" style={{ borderBottom: 'none', paddingBottom: 0 }}>
            {[
              { id: 'calendar', label: 'Calendar View' },
              { id: 'daily', label: 'Daily Roster' },
              { id: 'weekly', label: 'Weekly Roster' },
              { id: 'monthly', label: 'Monthly Roster' },
              ...(isManagerOrAdmin ? [{ id: 'shifts', label: 'Manage Shifts' }] : []),
            ].map((t) => (
              <button key={t.id} className={`tab-btn ${viewMode === t.id ? 'active' : ''}`} onClick={() => setViewMode(t.id)}>
                {t.label}
              </button>
            ))}
          </div>

          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <input type="date" className="form-control" style={{ width: 165 }} value={selectedDate} onChange={(e) => setSelectedDate(e.target.value)} />
            {user?.role === 'ADMIN' && (
              <select className="form-control" style={{ width: 185 }} value={deptFilter} onChange={(e) => setDeptFilter(e.target.value)}>
                <option value="">All Departments</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            )}
            {isManagerOrAdmin && viewMode !== 'shifts' && (
              <select className="form-control" style={{ width: 190 }} value={empFilter} onChange={(e) => setEmpFilter(e.target.value)}>
                <option value="">All Employees</option>
                {employees.map((e) => <option key={e.id} value={e.id}>{e.fullName}</option>)}
              </select>
            )}
          </div>
        </div>
      </div>

      {error && <ErrorState message={error} onRetry={loadData} />}

      {loading ? (
        <SkeletonRows count={5} />
      ) : viewMode === 'calendar' ? (
        <div className="card">
          <div className="calendar-grid">
            {['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((d) => (
              <div key={d} className="calendar-day-header">{d}</div>
            ))}
            {calendarDays.map((iso, idx) => {
              if (!iso) return <div key={`blank-${idx}`} className="calendar-cell" style={{ opacity: 0.3 }} />;
              const items = roster.filter((r) => r.shiftDate === iso);
              return (
                <div key={iso} className={`calendar-cell ${iso === todayIso ? 'today' : ''}`}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.78rem', fontWeight: 700 }}>
                    <span>{Number(iso.slice(8))}</span>
                    {items.length > 0 && <span style={{ color: 'var(--accent)' }}>{items.length}</span>}
                  </div>
                  {items.slice(0, 3).map((item) => (
                    <div key={item.assignmentId || `${item.shiftId}-${item.employeeId}`} className="calendar-chip" title={`${item.shiftName} - ${item.employeeName}`}>
                      {item.startTime.slice(0, 5)} {item.employeeName.split(' ')[0]} ({item.shiftType[0]})
                    </div>
                  ))}
                  {items.length > 3 && (
                    <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>+{items.length - 3} more</div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      ) : viewMode === 'shifts' && isManagerOrAdmin ? (
        <div className="card">
          {shifts.length === 0 ? (
            <EmptyState icon={Calendar} title="No shifts in this date range" description="Create shifts manually or adjust your selected month/department." />
          ) : (
            <div className="table-wrapper">
              <table className="data-table responsive-table">
                <thead>
                  <tr>
                    <th>Date &amp; Time</th>
                    <th>Shift</th>
                    <th>Department &amp; Skills</th>
                    <th>Assigned Staff</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {shifts.map((s) => (
                    <tr key={s.id}>
                      <td data-label="Date">
                        <div style={{ fontWeight: 600 }}>{s.shiftDate}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                          {s.startTime.slice(0, 5)} - {s.endTime.slice(0, 5)} ({s.netDurationMinutes / 60}h)
                        </div>
                      </td>
                      <td data-label="Shift">
                        <div style={{ fontWeight: 600 }}>{s.shiftName}</div>
                        <StatusBadge value={s.shiftType} />
                      </td>
                      <td data-label="Dept & Skills">
                        <div>{s.departmentName}</div>
                        <div style={{ display: 'flex', gap: 4, flexWrap: 'wrap', marginTop: 4 }}>
                          {(s.requiredSkills || []).map((sk) => <span key={sk} className="badge badge-neutral">{sk}</span>)}
                        </div>
                      </td>
                      <td data-label="Assigned">
                        <div style={{ fontSize: '0.82rem', marginBottom: 4 }}>
                          {s.assignedCount} / {s.requiredEmployees} filled
                        </div>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                          {(s.assignments || []).map((a) => (
                            <span key={a.assignmentId} className="badge badge-accent" style={{ justifyContent: 'space-between' }}>
                              {a.employeeName}
                              <button
                                onClick={() => handleUnassign(a.assignmentId)}
                                style={{ background: 'none', border: 'none', cursor: 'pointer', color: 'inherit', marginLeft: 4 }}
                                title="Unassign"
                              >
                                <X size={12} />
                              </button>
                            </span>
                          ))}
                        </div>
                      </td>
                      <td data-label="Status"><StatusBadge value={s.status} /></td>
                      <td data-label="Actions">
                        <div style={{ display: 'flex', gap: 6, justifyContent: 'flex-end' }}>
                          {s.assignedCount < s.requiredEmployees && (
                            <button className="btn btn-primary btn-sm" onClick={() => openAssignModal(s)} title="Assign Employee">
                              <UserPlus size={14} />
                            </button>
                          )}
                          <button className="btn btn-secondary btn-sm" onClick={() => openEditShift(s)}>Edit</button>
                          <button className="btn btn-danger btn-sm" onClick={() => handleDeleteShift(s)}>
                            <Trash2 size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      ) : (
        <div className="card">
          {roster.length === 0 ? (
            <EmptyState title="No roster assignments found" description="No scheduled shifts found for the selected view window." />
          ) : (
            <div className="table-wrapper">
              <table className="data-table responsive-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Shift</th>
                    <th>Employee</th>
                    <th>Department</th>
                    <th>Timing</th>
                    <th>Source</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {roster.map((r) => (
                    <tr key={r.assignmentId || `${r.shiftId}-${r.employeeId}`}>
                      <td data-label="Date">{r.shiftDate}</td>
                      <td data-label="Shift"><strong>{r.shiftName}</strong> <StatusBadge value={r.shiftType} /></td>
                      <td data-label="Employee">{r.employeeName} ({r.employeeCode})</td>
                      <td data-label="Department">{r.departmentName}</td>
                      <td data-label="Timing">{r.startTime.slice(0, 5)} - {r.endTime.slice(0, 5)}</td>
                      <td data-label="Source"><StatusBadge value={r.assignmentSource} /></td>
                      <td data-label="Status"><StatusBadge value={r.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {shiftModal && (
        <Modal title={shiftModal === 'create' ? 'Create Shift' : 'Update Shift'} onClose={() => setShiftModal(null)}>
          <form onSubmit={saveShift} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Shift Name *</label>
                <input className="form-control" required value={shiftForm.shiftName} onChange={(e) => setShiftForm({ ...shiftForm, shiftName: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Shift Type *</label>
                <select className="form-control" value={shiftForm.shiftType} onChange={(e) => setShiftForm({ ...shiftForm, shiftType: e.target.value })}>
                  <option value="MORNING">MORNING</option>
                  <option value="EVENING">EVENING</option>
                  <option value="NIGHT">NIGHT</option>
                  <option value="GENERAL">GENERAL</option>
                  <option value="CUSTOM">CUSTOM</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Department *</label>
                <select className="form-control" disabled={user?.role !== 'ADMIN'} value={shiftForm.departmentId} onChange={(e) => setShiftForm({ ...shiftForm, departmentId: e.target.value })}>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Shift Date *</label>
                <input type="date" className="form-control" required value={shiftForm.shiftDate} onChange={(e) => setShiftForm({ ...shiftForm, shiftDate: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Start Time *</label>
                <input type="time" className="form-control" required value={shiftForm.startTime} onChange={(e) => setShiftForm({ ...shiftForm, startTime: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">End Time *</label>
                <input type="time" className="form-control" required value={shiftForm.endTime} onChange={(e) => setShiftForm({ ...shiftForm, endTime: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Break (minutes)</label>
                <input type="number" min={0} className="form-control" value={shiftForm.breakDurationMinutes} onChange={(e) => setShiftForm({ ...shiftForm, breakDurationMinutes: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Required Employees *</label>
                <input type="number" min={1} className="form-control" required value={shiftForm.requiredEmployees} onChange={(e) => setShiftForm({ ...shiftForm, requiredEmployees: e.target.value })} />
              </div>
            </div>
            <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.88rem' }}>
              <input type="checkbox" checked={shiftForm.crossesMidnight} onChange={(e) => setShiftForm({ ...shiftForm, crossesMidnight: e.target.checked })} />
              Overnight shift (crosses midnight)
            </label>
            <div className="form-group">
              <label className="form-label">Required Skills (comma separated)</label>
              <input className="form-control" placeholder="Kubernetes, Linux" value={shiftForm.requiredSkillsText} onChange={(e) => setShiftForm({ ...shiftForm, requiredSkillsText: e.target.value })} />
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setShiftModal(null)}>Cancel</button>
              <button type="submit" className="btn btn-primary">Save Shift</button>
            </div>
          </form>
        </Modal>
      )}

      {assignTargetShift && (
        <Modal title={`Assign Employee to ${assignTargetShift.shiftName}`} onClose={() => setAssignTargetShift(null)} maxWidth={480}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div style={{ fontSize: '0.88rem', color: 'var(--text-secondary)' }}>
              {assignTargetShift.shiftDate} • {assignTargetShift.startTime.slice(0, 5)} - {assignTargetShift.endTime.slice(0, 5)}
            </div>
            <div className="form-group">
              <label className="form-label">Select Employee</label>
              <select className="form-control" value={assignEmpId} onChange={(e) => onSelectAssignEmployee(e.target.value)}>
                {employees
                  .filter((e) => e.departmentId === assignTargetShift.departmentId)
                  .map((e) => (
                    <option key={e.id} value={e.id}>{e.fullName} ({e.designation})</option>
                  ))}
              </select>
            </div>

            {conflictCheck && (
              <div
                style={{
                  padding: 12,
                  borderRadius: 8,
                  background: conflictCheck.valid ? 'var(--success-soft)' : 'var(--danger-soft)',
                  color: conflictCheck.valid ? 'var(--success)' : 'var(--danger)',
                  fontSize: '0.85rem',
                }}
              >
                {conflictCheck.valid
                  ? 'All constraints passed (no overlaps, leaves, rest violations, or hour cap breaches).'
                  : `Conflicts detected: ${conflictCheck.conflicts.join('; ')}`}
              </div>
            )}

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button className="btn btn-secondary" onClick={() => setAssignTargetShift(null)}>Cancel</button>
              <button className="btn btn-primary" disabled={!assignEmpId || (conflictCheck && !conflictCheck.valid)} onClick={confirmAssign}>
                Confirm Assignment
              </button>
            </div>
          </div>
        </Modal>
      )}
    </>
  );
}
