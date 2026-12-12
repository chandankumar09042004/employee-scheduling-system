import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  Clock,
  Moon,
  PlaneTakeoff,
  Repeat,
  Sparkles,
  UserCheck,
  Users,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { attendanceApi, dashboardApi, getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

const CHART_COLORS = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6'];

export default function DashboardPage() {
  const { user, liveTick } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyAttendance, setBusyAttendance] = useState(false);
  const [empScheduleTab, setEmpScheduleTab] = useState('upcoming');

  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = isManagerOrAdmin ? await dashboardApi.admin() : await dashboardApi.employee();
      setData(res);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [isManagerOrAdmin]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard, liveTick]);

  const handleQuickAttendance = async (action, assignmentId) => {
    setBusyAttendance(true);
    try {
      if (action === 'in') {
        await attendanceApi.checkIn({ shiftAssignmentId: assignmentId });
        showToast('Checked in successfully!', 'success');
      } else {
        await attendanceApi.checkOut({ shiftAssignmentId: assignmentId });
        showToast('Checked out and shift completed!', 'success');
      }
      loadDashboard();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    } finally {
      setBusyAttendance(false);
    }
  };

  if (loading && !data) {
    return (
      <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
        <SkeletonRows count={2} height={90} />
        <SkeletonRows count={3} height={180} />
      </div>
    );
  }

  if (error) return <ErrorState message={error} onRetry={loadDashboard} />;
  if (!data) return null;

  if (isManagerOrAdmin) {
    return (
      <>
        <div className="page-header">
          <div>
            <h1 className="page-title">
              {user.role === 'ADMIN' ? 'Executive Workforce Overview' : `${user.departmentName} Manager Dashboard`}
            </h1>
            <p className="page-subtitle">Live operational metrics, shift coverage, and AI fairness analytics from MySQL</p>
          </div>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <button className="btn btn-secondary" onClick={() => navigate('/roster')}>
              View Roster
            </button>
            <button className="btn btn-primary" onClick={() => navigate('/ai-scheduler')}>
              <Sparkles size={16} /> Generate AI Roster
            </button>
          </div>
        </div>

        <div className="kpi-grid">
          <div className="kpi-card">
            <div>
              <div className="kpi-label">Total Employees</div>
              <div className="kpi-value">{data.totalEmployees}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--success)' }}>{data.activeEmployees} active</div>
            </div>
            <div className="kpi-icon" style={{ background: 'var(--accent-soft)', color: 'var(--accent)' }}>
              <Users size={22} />
            </div>
          </div>

          <div className="kpi-card">
            <div>
              <div className="kpi-label">Scheduled Today</div>
              <div className="kpi-value">{data.todayScheduledEmployees}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Active shift staff</div>
            </div>
            <div className="kpi-icon" style={{ background: 'var(--success-soft)', color: 'var(--success)' }}>
              <UserCheck size={22} />
            </div>
          </div>

          <div className="kpi-card">
            <div>
              <div className="kpi-label">Unassigned Shifts</div>
              <div className="kpi-value">{data.unassignedShifts}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--warning)' }}>Open or partial coverage</div>
            </div>
            <div className="kpi-icon" style={{ background: 'var(--warning-soft)', color: 'var(--warning)' }}>
              <CalendarClock size={22} />
            </div>
          </div>

          <div className="kpi-card">
            <div>
              <div className="kpi-label">Pending Leaves / Swaps</div>
              <div className="kpi-value">{data.pendingLeaveRequests + data.pendingSwapRequests}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                {data.pendingLeaveRequests} leaves • {data.pendingSwapRequests} swaps
              </div>
            </div>
            <div className="kpi-icon" style={{ background: 'var(--info-soft)', color: 'var(--info)' }}>
              <PlaneTakeoff size={22} />
            </div>
          </div>

          <div className="kpi-card">
            <div>
              <div className="kpi-label">Scheduling Conflicts</div>
              <div className="kpi-value">{data.schedulingConflictsCount}</div>
              <div style={{ fontSize: '0.78rem', color: data.schedulingConflictsCount > 0 ? 'var(--danger)' : 'var(--success)' }}>
                {data.schedulingConflictsCount > 0 ? 'Requires attention' : 'All constraints clean'}
              </div>
            </div>
            <div className="kpi-icon" style={{ background: data.schedulingConflictsCount > 0 ? 'var(--danger-soft)' : 'var(--success-soft)', color: data.schedulingConflictsCount > 0 ? 'var(--danger)' : 'var(--success)' }}>
              <AlertTriangle size={22} />
            </div>
          </div>
        </div>

        <div className="grid-2">
          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Weekly Shift Distribution (Total vs Night Shifts)</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              <ResponsiveContainer>
                <BarChart data={data.weeklyShiftDistribution}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border-color)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" fontSize={12} />
                  <YAxis stroke="var(--text-muted)" fontSize={12} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="value" name="Total Shifts" fill="#6366f1" radius={[6, 6, 0, 0]} />
                  <Bar dataKey="secondaryValue" name="Night Shifts" fill="#0ea5e9" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Department Headcount &amp; Shift Mix</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              <ResponsiveContainer>
                <PieChart>
                  <Pie
                    data={data.departmentHeadcount}
                    dataKey="value"
                    nameKey="label"
                    cx="50%"
                    cy="50%"
                    outerRadius={92}
                    label={({ label, value }) => `${label}: ${value}`}
                  >
                    {data.departmentHeadcount.map((_, idx) => (
                      <Cell key={idx} fill={CHART_COLORS[idx % CHART_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Employee Working Hours (Current Month)</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              {data.employeeWorkingHours.length === 0 ? (
                <EmptyState title="No shifts assigned this month" description="Assign or generate an AI roster to view hour analytics." />
              ) : (
                <ResponsiveContainer>
                  <BarChart data={data.employeeWorkingHours} layout="vertical" margin={{ left: 20 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--border-color)" />
                    <XAxis type="number" stroke="var(--text-muted)" fontSize={12} />
                    <YAxis dataKey="label" type="category" stroke="var(--text-muted)" fontSize={12} width={110} />
                    <Tooltip />
                    <Bar dataKey="value" name="Scheduled Hours" fill="#10b981" radius={[0, 6, 6, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </div>
          </div>

          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Attendance Analytics (Current Month)</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              <ResponsiveContainer>
                <BarChart data={data.attendanceAnalytics}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border-color)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" fontSize={12} />
                  <YAxis stroke="var(--text-muted)" fontSize={12} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="value" name="Check-ins" fill="#f59e0b" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Monthly Shift Type Distribution</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              <ResponsiveContainer>
                <BarChart data={data.monthlyShiftDistribution}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border-color)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" fontSize={12} />
                  <YAxis stroke="var(--text-muted)" fontSize={12} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="value" name="Shifts" fill="#8b5cf6" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Night Shift Fairness Distribution</h3>
            </div>
            <div style={{ width: '100%', height: 270 }}>
              {data.nightShiftDistribution?.length === 0 ? (
                <EmptyState title="No night shifts assigned this month" description="Night shift distribution appears once night shifts are scheduled." />
              ) : (
                <ResponsiveContainer>
                  <BarChart data={data.nightShiftDistribution}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--border-color)" />
                    <XAxis dataKey="label" stroke="var(--text-muted)" fontSize={11} />
                    <YAxis stroke="var(--text-muted)" fontSize={12} allowDecimals={false} />
                    <Tooltip />
                    <Bar dataKey="value" name="Night Shifts" fill="#0ea5e9" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </div>
          </div>
        </div>
      </>
    );
  }

  // Personalized Employee Dashboard
  const todaysShift = data.todaysShift;
  const activeScheduleList =
    empScheduleTab === 'weekly'
      ? data.weeklySchedule || []
      : empScheduleTab === 'monthly'
        ? data.monthlySchedule || []
        : data.upcomingShifts || [];
  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Welcome, {data.profile?.fullName}</h1>
          <p className="page-subtitle">
            {data.profile?.designation} • {data.profile?.departmentName} • Code: {data.profile?.employeeCode}
          </p>
        </div>
        <div style={{ display: 'flex', gap: 10 }}>
          <button className="btn btn-secondary" onClick={() => navigate('/leaves')}>Apply Leave</button>
          <button className="btn btn-primary" onClick={() => navigate('/swaps')}>
            <Repeat size={16} /> Request Shift Swap
          </button>
        </div>
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Scheduled Hours (Month)</div>
            <div className="kpi-value">{data.totalWorkingHoursThisMonth}h</div>
            <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Target: {data.profile?.weeklyWorkingHours}h/wk</div>
          </div>
          <div className="kpi-icon" style={{ background: 'var(--accent-soft)', color: 'var(--accent)' }}>
            <Clock size={22} />
          </div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">Night Shifts (Month)</div>
            <div className="kpi-value">{data.nightShiftsCountThisMonth}</div>
            <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Balanced via OR-Tools</div>
          </div>
          <div className="kpi-icon" style={{ background: 'var(--info-soft)', color: 'var(--info)' }}>
            <Moon size={22} />
          </div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">Pending Requests</div>
            <div className="kpi-value">{data.pendingLeaveRequestsCount + data.pendingSwapRequestsCount}</div>
            <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
              {data.pendingLeaveRequestsCount} leave • {data.pendingSwapRequestsCount} swap
            </div>
          </div>
          <div className="kpi-icon" style={{ background: 'var(--warning-soft)', color: 'var(--warning)' }}>
            <PlaneTakeoff size={22} />
          </div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">Worked Hours (Attendance)</div>
            <div className="kpi-value">{data.attendanceSummary?.totalWorkedHours ?? 0}h</div>
            <div style={{ fontSize: '0.78rem', color: 'var(--success)' }}>
              {data.attendanceSummary?.completedShifts ?? 0} shifts completed
            </div>
          </div>
          <div className="kpi-icon" style={{ background: 'var(--success-soft)', color: 'var(--success)' }}>
            <CheckCircle2 size={22} />
          </div>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Today&apos;s Shift &amp; Attendance</h3>
            {todaysShift && <StatusBadge value={todaysShift.status} />}
          </div>
          {todaysShift ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div>
                <div style={{ fontSize: '1.15rem', fontWeight: 700 }}>{todaysShift.shiftName}</div>
                <div style={{ color: 'var(--text-secondary)', fontSize: '0.9rem' }}>
                  {todaysShift.shiftDate} • {todaysShift.startTime} - {todaysShift.endTime} ({todaysShift.netDurationMinutes / 60}h net)
                </div>
              </div>
              <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                <button
                  className="btn btn-success"
                  disabled={busyAttendance}
                  onClick={() => handleQuickAttendance('in', todaysShift.assignmentId)}
                >
                  Check In Now
                </button>
                <button
                  className="btn btn-secondary"
                  disabled={busyAttendance}
                  onClick={() => handleQuickAttendance('out', todaysShift.assignmentId)}
                >
                  Check Out
                </button>
              </div>
            </div>
          ) : (
            <EmptyState
              title="No shift scheduled today"
              description="Enjoy your off day! Check upcoming shifts for your next scheduled assignment."
            />
          )}
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Leave Balances ({new Date().getFullYear()})</h3>
          </div>
          <div className="form-grid">
            {data.leaveBalances?.map((lb) => (
              <div key={lb.id} style={{ padding: 12, borderRadius: 10, background: 'var(--bg-subtle)', border: '1px solid var(--border-color)' }}>
                <div style={{ fontSize: '0.78rem', fontWeight: 700, color: 'var(--text-muted)' }}>{lb.leaveType}</div>
                <div style={{ fontSize: '1.35rem', fontWeight: 700, margin: '4px 0' }}>{lb.remainingDays} days</div>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
                  Used: {lb.usedDays} • Pending: {lb.pendingDays} / {lb.totalDays}
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <div className="tabs" style={{ borderBottom: 'none', paddingBottom: 0 }}>
            <button className={`tab-btn ${empScheduleTab === 'upcoming' ? 'active' : ''}`} onClick={() => setEmpScheduleTab('upcoming')}>
              Upcoming Shifts ({data.upcomingShifts?.length || 0})
            </button>
            <button className={`tab-btn ${empScheduleTab === 'weekly' ? 'active' : ''}`} onClick={() => setEmpScheduleTab('weekly')}>
              Weekly Schedule ({data.weeklySchedule?.length || 0})
            </button>
            <button className={`tab-btn ${empScheduleTab === 'monthly' ? 'active' : ''}`} onClick={() => setEmpScheduleTab('monthly')}>
              Monthly Schedule ({data.monthlySchedule?.length || 0})
            </button>
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button className="btn btn-secondary btn-sm" onClick={() => navigate('/notifications')}>
              Notifications ({data.unreadNotificationsCount || 0} unread)
            </button>
            <button className="btn btn-secondary btn-sm" onClick={() => navigate('/roster')}>
              Open Full Calendar
            </button>
          </div>
        </div>
        {activeScheduleList.length === 0 ? (
          <EmptyState title="No shifts in this view" description="Once a manager publishes your roster, it will appear here automatically." />
        ) : (
          <div className="table-wrapper">
            <table className="data-table responsive-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Shift</th>
                  <th>Type</th>
                  <th>Timing</th>
                  <th>Source</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {activeScheduleList.map((s) => (
                  <tr key={s.assignmentId || `${s.shiftId}-${s.shiftDate}`}>
                    <td data-label="Date">{s.shiftDate}</td>
                    <td data-label="Shift"><strong>{s.shiftName}</strong></td>
                    <td data-label="Type"><StatusBadge value={s.shiftType} /></td>
                    <td data-label="Timing">{s.startTime} - {s.endTime}</td>
                    <td data-label="Source"><StatusBadge value={s.assignmentSource} /></td>
                    <td data-label="Status"><StatusBadge value={s.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}
