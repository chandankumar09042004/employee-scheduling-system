import React, { useCallback, useEffect, useState } from 'react';
import { Building2, Plus, Save, Sliders } from 'lucide-react';
import { departmentApi, getErrorMessage, rulesApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { ErrorState, Modal, SkeletonRows } from '../components/UIPrimitives';

export default function AdminSettingsPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const isAdmin = user?.role === 'ADMIN';

  const [departments, setDepartments] = useState([]);
  const [selectedDeptId, setSelectedDeptId] = useState('');
  const [rule, setRule] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [showDeptModal, setShowDeptModal] = useState(false);
  const [deptForm, setDeptForm] = useState({ code: '', name: '', description: '' });

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const depts = await departmentApi.list();
      setDepartments(depts);
      const targetDept = isAdmin ? (selectedDeptId || null) : user?.departmentId;
      const effRule = await rulesApi.effective(targetDept);
      setRule({ ...effRule, departmentId: targetDept ? Number(targetDept) : null });
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [isAdmin, selectedDeptId, user?.departmentId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleSaveRule = async (e) => {
    e.preventDefault();
    try {
      const saved = await rulesApi.upsert({
        ...rule,
        departmentId: isAdmin ? (selectedDeptId ? Number(selectedDeptId) : null) : user?.departmentId,
        minRestHoursBetweenShifts: Number(rule.minRestHoursBetweenShifts),
        maxConsecutiveWorkDays: Number(rule.maxConsecutiveWorkDays),
        maxNightShiftsPerWeek: Number(rule.maxNightShiftsPerWeek),
        minWeeklyOffDays: Number(rule.minWeeklyOffDays),
        fairnessWeight: Number(rule.fairnessWeight),
        preferenceWeight: Number(rule.preferenceWeight),
      });
      setRule(saved);
      showToast('AI Scheduling rules updated in MySQL!', 'success');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleCreateDept = async (e) => {
    e.preventDefault();
    try {
      await departmentApi.create(deptForm);
      showToast('Department created!', 'success');
      setShowDeptModal(false);
      setDeptForm({ code: '', name: '', description: '' });
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  if (loading && !rule) return <SkeletonRows count={4} />;
  if (error) return <ErrorState message={error} onRetry={loadData} />;

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Departments &amp; AI Scheduling Rules</h1>
          <p className="page-subtitle">Configure hard labor rules and OR-Tools optimization weights</p>
        </div>
        {isAdmin && (
          <button className="btn btn-primary" onClick={() => setShowDeptModal(true)}>
            <Plus size={18} /> Add Department
          </button>
        )}
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Sliders size={18} color="var(--accent)" /> Constraint &amp; Fairness Rules
            </h3>
            {isAdmin && (
              <select className="form-control" style={{ width: 200 }} value={selectedDeptId} onChange={(e) => setSelectedDeptId(e.target.value)}>
                <option value="">Global Default</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            )}
          </div>

          {rule && (
            <form onSubmit={handleSaveRule} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div className="form-grid">
                <div className="form-group">
                  <label className="form-label">Min Rest Hours Between Shifts</label>
                  <input type="number" min={0} max={24} className="form-control" value={rule.minRestHoursBetweenShifts} onChange={(e) => setRule({ ...rule, minRestHoursBetweenShifts: e.target.value })} />
                </div>
                <div className="form-group">
                  <label className="form-label">Max Consecutive Work Days</label>
                  <input type="number" min={1} max={14} className="form-control" value={rule.maxConsecutiveWorkDays} onChange={(e) => setRule({ ...rule, maxConsecutiveWorkDays: e.target.value })} />
                </div>
                <div className="form-group">
                  <label className="form-label">Max Night Shifts Per Week</label>
                  <input type="number" min={0} max={7} className="form-control" value={rule.maxNightShiftsPerWeek} onChange={(e) => setRule({ ...rule, maxNightShiftsPerWeek: e.target.value })} />
                </div>
                <div className="form-group">
                  <label className="form-label">Min Weekly Off Days</label>
                  <input type="number" min={0} max={4} className="form-control" value={rule.minWeeklyOffDays} onChange={(e) => setRule({ ...rule, minWeeklyOffDays: e.target.value })} />
                </div>
                <div className="form-group">
                  <label className="form-label">Fairness Objective Weight</label>
                  <input type="number" min={0} max={100} className="form-control" value={rule.fairnessWeight} onChange={(e) => setRule({ ...rule, fairnessWeight: e.target.value })} />
                </div>
                <div className="form-group">
                  <label className="form-label">Preference Objective Weight</label>
                  <input type="number" min={0} max={100} className="form-control" value={rule.preferenceWeight} onChange={(e) => setRule({ ...rule, preferenceWeight: e.target.value })} />
                </div>
              </div>

              <label style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <input type="checkbox" checked={Boolean(rule.enforceSkillMatch)} onChange={(e) => setRule({ ...rule, enforceSkillMatch: e.target.checked })} />
                Enforce required skills on every shift
              </label>
              <label style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <input type="checkbox" checked={Boolean(rule.enforceDepartmentMatch)} onChange={(e) => setRule({ ...rule, enforceDepartmentMatch: e.target.checked })} />
                Enforce department matching
              </label>

              <button type="submit" className="btn btn-primary" style={{ alignSelf: 'flex-start' }}>
                <Save size={16} /> Save Scheduling Rules
              </button>
            </form>
          )}
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Building2 size={18} color="var(--accent)" /> Departments ({departments.length})
            </h3>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {departments.map((d) => (
              <div key={d.id} style={{ padding: 12, borderRadius: 10, background: 'var(--bg-subtle)', border: '1px solid var(--border-color)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 600 }}>
                  <span>{d.name} ({d.code})</span>
                  <span className="badge badge-accent">{d.employeeCount} staff</span>
                </div>
                <div style={{ fontSize: '0.82rem', color: 'var(--text-muted)', marginTop: 4 }}>{d.description}</div>
                {d.managerName && (
                  <div style={{ fontSize: '0.78rem', color: 'var(--text-secondary)', marginTop: 4 }}>Manager: {d.managerName}</div>
                )}
              </div>
            ))}
          </div>
        </div>
      </div>

      {showDeptModal && (
        <Modal title="Create Department" onClose={() => setShowDeptModal(false)} maxWidth={440}>
          <form onSubmit={handleCreateDept} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-group">
              <label className="form-label">Code *</label>
              <input className="form-control" required maxLength={30} placeholder="SEC" value={deptForm.code} onChange={(e) => setDeptForm({ ...deptForm, code: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label">Department Name *</label>
              <input className="form-control" required placeholder="Security Operations" value={deptForm.name} onChange={(e) => setDeptForm({ ...deptForm, name: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label">Description</label>
              <textarea rows={3} className="form-control" value={deptForm.description} onChange={(e) => setDeptForm({ ...deptForm, description: e.target.value })} />
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setShowDeptModal(false)}>Cancel</button>
              <button type="submit" className="btn btn-primary">Create</button>
            </div>
          </form>
        </Modal>
      )}
    </>
  );
}
