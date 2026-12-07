import React, { useCallback, useEffect, useState } from 'react';
import { BarChart3, Edit3, Plus, Search, UserMinus, UserPlus } from 'lucide-react';
import { departmentApi, employeeApi, getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, Modal, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

const defaultForm = (deptId = '') => ({
  fullName: '',
  email: '',
  password: '',
  phoneNumber: '',
  departmentId: deptId,
  designation: '',
  joiningDate: new Date().toISOString().slice(0, 10),
  employmentStatus: 'ACTIVE',
  shiftPreference: 'ANY',
  weeklyWorkingHours: 40,
  role: 'EMPLOYEE',
  skillsText: '',
  availabilities: DAYS.map((d) => ({ dayOfWeek: d, isAvailable: true, preferredShiftType: 'ANY' })),
});

export default function EmployeesPage() {
  const { user } = useAuth();
  const { showToast, confirm } = useToast();

  const [employees, setEmployees] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [designations, setDesignations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [search, setSearch] = useState('');
  const [deptFilter, setDeptFilter] = useState('');
  const [desigFilter, setDesigFilter] = useState('');
  const [skillFilter, setSkillFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);

  const [modalMode, setModalMode] = useState(null); // null | 'create' | 'edit'
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(defaultForm());
  const [saving, setSaving] = useState(false);

  const [detailEmp, setDetailEmp] = useState(null);
  const [detailStats, setDetailStats] = useState(null);

  const isAdmin = user?.role === 'ADMIN';

  const loadMeta = useCallback(async () => {
    try {
      const [depts, desigs] = await Promise.all([departmentApi.list(), employeeApi.designations()]);
      setDepartments(depts);
      setDesignations(desigs);
    } catch {
      // handled on main fetch
    }
  }, []);

  const loadEmployees = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await employeeApi.search({
        search: search || undefined,
        departmentId: deptFilter || undefined,
        designation: desigFilter || undefined,
        skill: skillFilter || undefined,
        status: statusFilter || undefined,
        page,
        size: 12,
      });
      setEmployees(res.content || []);
      setTotalPages(Math.max(1, res.totalPages || 1));
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, deptFilter, desigFilter, skillFilter, statusFilter, page]);

  useEffect(() => {
    loadMeta();
  }, [loadMeta]);

  useEffect(() => {
    loadEmployees();
  }, [loadEmployees]);

  const openCreate = () => {
    const defaultDept = isAdmin ? (departments[0]?.id ? String(departments[0].id) : '') : String(user?.departmentId || '');
    setForm(defaultForm(defaultDept));
    setEditingId(null);
    setModalMode('create');
  };

  const openEdit = (emp) => {
    const availMap = {};
    (emp.availabilities || []).forEach((a) => {
      availMap[a.dayOfWeek] = a;
    });
    setForm({
      fullName: emp.fullName,
      email: emp.email,
      password: '',
      phoneNumber: emp.phoneNumber || '',
      departmentId: String(emp.departmentId),
      designation: emp.designation,
      joiningDate: emp.joiningDate || new Date().toISOString().slice(0, 10),
      employmentStatus: emp.employmentStatus,
      shiftPreference: emp.shiftPreference,
      weeklyWorkingHours: emp.weeklyWorkingHours,
      role: emp.role,
      skillsText: (emp.skills || []).map((s) => s.skillName).join(', '),
      availabilities: DAYS.map(
        (d) => availMap[d] || { dayOfWeek: d, isAvailable: true, preferredShiftType: 'ANY' }
      ),
    });
    setEditingId(emp.id);
    setModalMode('edit');
  };

  const openDetails = async (emp) => {
    setDetailEmp(emp);
    setDetailStats(null);
    try {
      const stats = await employeeApi.stats(emp.id);
      setDetailStats(stats);
    } catch {
      // ignore
    }
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const skills = form.skillsText
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean)
        .map((skillName) => ({ skillName, proficiencyLevel: 'INTERMEDIATE' }));

      const payload = {
        fullName: form.fullName,
        phoneNumber: form.phoneNumber,
        departmentId: Number(form.departmentId),
        designation: form.designation,
        joiningDate: form.joiningDate,
        employmentStatus: form.employmentStatus,
        shiftPreference: form.shiftPreference,
        weeklyWorkingHours: Number(form.weeklyWorkingHours),
        role: isAdmin ? form.role : undefined,
        skills,
        availabilities: form.availabilities,
      };

      if (modalMode === 'create') {
        await employeeApi.create({ ...payload, email: form.email, password: form.password || undefined });
        showToast('Employee added to database!', 'success');
      } else {
        await employeeApi.update(editingId, payload);
        showToast('Employee record updated!', 'success');
      }
      setModalMode(null);
      loadEmployees();
      loadMeta();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async (emp) => {
    const ok = await confirm({
      title: 'Deactivate Employee',
      message: `Are you sure you want to deactivate ${emp.fullName}? Inactive employees are excluded from scheduling and login.`,
      confirmText: 'Deactivate',
      danger: true,
    });
    if (!ok) return;
    try {
      await employeeApi.deactivate(emp.id);
      showToast(`${emp.fullName} has been deactivated.`, 'info');
      loadEmployees();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Employee Management</h1>
          <p className="page-subtitle">Manage workforce profiles, skills, weekly hour caps, and availability</p>
        </div>
        <button className="btn btn-primary" onClick={openCreate}>
          <UserPlus size={18} /> Add Employee
        </button>
      </div>

      <div className="card">
        <div className="form-grid">
          <div className="form-group">
            <label className="form-label">Search</label>
            <div style={{ position: 'relative' }}>
              <Search size={16} style={{ position: 'absolute', left: 10, top: 11, color: 'var(--text-muted)' }} />
              <input
                className="form-control"
                style={{ paddingLeft: 32 }}
                placeholder="Name, code, email..."
                value={search}
                onChange={(e) => { setSearch(e.target.value); setPage(0); }}
              />
            </div>
          </div>

          {isAdmin && (
            <div className="form-group">
              <label className="form-label">Department</label>
              <select className="form-control" value={deptFilter} onChange={(e) => { setDeptFilter(e.target.value); setPage(0); }}>
                <option value="">All Departments</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </div>
          )}

          <div className="form-group">
            <label className="form-label">Designation</label>
            <select className="form-control" value={desigFilter} onChange={(e) => { setDesigFilter(e.target.value); setPage(0); }}>
              <option value="">All Designations</option>
              {designations.map((d) => <option key={d} value={d}>{d}</option>)}
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">Skill</label>
            <input
              className="form-control"
              placeholder="e.g. Kubernetes, Triage"
              value={skillFilter}
              onChange={(e) => { setSkillFilter(e.target.value); setPage(0); }}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Status</label>
            <select className="form-control" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}>
              <option value="">All Statuses</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="ON_LEAVE">ON LEAVE</option>
              <option value="INACTIVE">INACTIVE</option>
            </select>
          </div>
        </div>
      </div>

      {error && <ErrorState message={error} onRetry={loadEmployees} />}

      <div className="card">
        {loading ? (
          <SkeletonRows count={5} />
        ) : employees.length === 0 ? (
          <EmptyState
            title="No employees matched"
            description="Adjust your search filters or add a new employee."
            action={<button className="btn btn-primary" onClick={openCreate}><Plus size={16} /> Add Employee</button>}
          />
        ) : (
          <>
            <div className="table-wrapper">
              <table className="data-table responsive-table">
                <thead>
                  <tr>
                    <th>Employee</th>
                    <th>Department &amp; Role</th>
                    <th>Skills</th>
                    <th>Preference / Cap</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {employees.map((emp) => (
                    <tr key={emp.id}>
                      <td data-label="Employee">
                        <div style={{ fontWeight: 600 }}>{emp.fullName}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                          {emp.employeeCode} • {emp.email}
                        </div>
                      </td>
                      <td data-label="Department">
                        <div>{emp.departmentName}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                          {emp.designation} ({emp.role})
                        </div>
                      </td>
                      <td data-label="Skills">
                        <div style={{ display: 'flex', gap: 4, flexWrap: 'wrap' }}>
                          {(emp.skills || []).map((s) => (
                            <span key={s.skillName} className="badge badge-neutral">{s.skillName}</span>
                          ))}
                        </div>
                      </td>
                      <td data-label="Preference">
                        <div>{emp.shiftPreference}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>{emp.weeklyWorkingHours}h / week</div>
                      </td>
                      <td data-label="Status">
                        <StatusBadge value={emp.employmentStatus} />
                      </td>
                      <td data-label="Actions">
                        <div style={{ display: 'flex', gap: 6, justifyContent: 'flex-end' }}>
                          <button className="btn btn-secondary btn-sm" onClick={() => openDetails(emp)} title="Stats & Profile">
                            <BarChart3 size={14} />
                          </button>
                          <button className="btn btn-secondary btn-sm" onClick={() => openEdit(emp)} title="Edit">
                            <Edit3 size={14} />
                          </button>
                          {emp.employmentStatus === 'ACTIVE' && (
                            <button className="btn btn-danger btn-sm" onClick={() => handleDeactivate(emp)} title="Deactivate">
                              <UserMinus size={14} />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 16 }}>
              <span style={{ fontSize: '0.84rem', color: 'var(--text-muted)' }}>
                Page {page + 1} of {totalPages}
              </span>
              <div style={{ display: 'flex', gap: 8 }}>
                <button className="btn btn-secondary btn-sm" disabled={page <= 0} onClick={() => setPage((p) => p - 1)}>
                  Previous
                </button>
                <button className="btn btn-secondary btn-sm" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>

      {modalMode && (
        <Modal
          title={modalMode === 'create' ? 'Add New Employee' : `Edit ${form.fullName}`}
          onClose={() => setModalMode(null)}
          maxWidth={720}
        >
          <form onSubmit={handleSave} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Full Name *</label>
                <input className="form-control" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
              </div>
              {modalMode === 'create' && (
                <div className="form-group">
                  <label className="form-label">Email *</label>
                  <input type="email" className="form-control" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
                </div>
              )}
              {modalMode === 'create' && (
                <div className="form-group">
                  <label className="form-label">Initial Password</label>
                  <input type="password" className="form-control" minLength={8} placeholder="Default: Welcome@123" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
                </div>
              )}
              <div className="form-group">
                <label className="form-label">Phone Number</label>
                <input className="form-control" value={form.phoneNumber} onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Department *</label>
                <select className="form-control" required disabled={!isAdmin} value={form.departmentId} onChange={(e) => setForm({ ...form, departmentId: e.target.value })}>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Designation *</label>
                <input className="form-control" required value={form.designation} onChange={(e) => setForm({ ...form, designation: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Joining Date</label>
                <input type="date" className="form-control" value={form.joiningDate} onChange={(e) => setForm({ ...form, joiningDate: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Status</label>
                <select className="form-control" value={form.employmentStatus} onChange={(e) => setForm({ ...form, employmentStatus: e.target.value })}>
                  <option value="ACTIVE">ACTIVE</option>
                  <option value="ON_LEAVE">ON LEAVE</option>
                  <option value="INACTIVE">INACTIVE</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Shift Preference</label>
                <select className="form-control" value={form.shiftPreference} onChange={(e) => setForm({ ...form, shiftPreference: e.target.value })}>
                  <option value="ANY">ANY</option>
                  <option value="MORNING">MORNING</option>
                  <option value="EVENING">EVENING</option>
                  <option value="NIGHT">NIGHT</option>
                  <option value="GENERAL">GENERAL</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Weekly Working Hours Cap</label>
                <input type="number" min={8} max={80} className="form-control" required value={form.weeklyWorkingHours} onChange={(e) => setForm({ ...form, weeklyWorkingHours: e.target.value })} />
              </div>
              {isAdmin && (
                <div className="form-group">
                  <label className="form-label">System Role</label>
                  <select className="form-control" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
                    <option value="EMPLOYEE">EMPLOYEE</option>
                    <option value="MANAGER">MANAGER</option>
                    <option value="ADMIN">ADMIN</option>
                  </select>
                </div>
              )}
            </div>

            <div className="form-group">
              <label className="form-label">Skills (comma separated)</label>
              <input className="form-control" placeholder="Kubernetes, Linux, Incident Lead" value={form.skillsText} onChange={(e) => setForm({ ...form, skillsText: e.target.value })} />
            </div>

            <div>
              <div className="form-label" style={{ marginBottom: 6 }}>Weekly Availability</div>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(145px, 1fr))', gap: 8 }}>
                {form.availabilities.map((slot, idx) => (
                  <label key={slot.dayOfWeek} style={{ display: 'flex', alignItems: 'center', gap: 8, padding: 8, borderRadius: 8, border: '1px solid var(--border-color)', fontSize: '0.82rem' }}>
                    <input
                      type="checkbox"
                      checked={slot.isAvailable}
                      onChange={(e) => {
                        const updated = [...form.availabilities];
                        updated[idx] = { ...slot, isAvailable: e.target.checked };
                        setForm({ ...form, availabilities: updated });
                      }}
                    />
                    <span>{slot.dayOfWeek.slice(0, 3)}</span>
                  </label>
                ))}
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 8 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setModalMode(null)}>Cancel</button>
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Employee'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {detailEmp && (
        <Modal title={`${detailEmp.fullName} — Profile & Statistics`} onClose={() => setDetailEmp(null)}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 8 }}>
              <div>
                <div style={{ fontWeight: 700 }}>{detailEmp.designation}</div>
                <div style={{ fontSize: '0.86rem', color: 'var(--text-muted)' }}>
                  {detailEmp.departmentName} • {detailEmp.employeeCode} • {detailEmp.email}
                </div>
              </div>
              <StatusBadge value={detailEmp.employmentStatus} />
            </div>

            {detailStats ? (
              <div className="form-grid">
                <div className="card" style={{ padding: 12 }}>
                  <div className="kpi-label">Shifts This Month</div>
                  <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detailStats.totalShiftsAssigned}</div>
                </div>
                <div className="card" style={{ padding: 12 }}>
                  <div className="kpi-label">Scheduled / Worked Hours</div>
                  <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>
                    {detailStats.totalScheduledHoursThisMonth}h / {detailStats.totalWorkedHoursThisMonth}h
                  </div>
                </div>
                <div className="card" style={{ padding: 12 }}>
                  <div className="kpi-label">Night Shifts</div>
                  <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detailStats.nightShiftsCount}</div>
                </div>
                <div className="card" style={{ padding: 12 }}>
                  <div className="kpi-label">Late Check-Ins / Leave Days</div>
                  <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>
                    {detailStats.lateCheckIns} / {detailStats.approvedLeaveDaysThisYear}d
                  </div>
                </div>
              </div>
            ) : (
              <SkeletonRows count={2} />
            )}
          </div>
        </Modal>
      )}
    </>
  );
}
