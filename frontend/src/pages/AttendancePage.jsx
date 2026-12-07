import React, { useCallback, useEffect, useState } from 'react';
import { Clock, Download, LogIn, LogOut } from 'lucide-react';
import { attendanceApi, getErrorMessage, schedulingApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { EmptyState, ErrorState, SkeletonRows, StatusBadge } from '../components/UIPrimitives';

export default function AttendancePage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const hasEmployeeProfile = Boolean(user?.employeeId);

  const [tab, setTab] = useState(isManagerOrAdmin && !hasEmployeeProfile ? 'report' : 'my');
  const [myRecords, setMyRecords] = useState([]);
  const [todayAssignments, setTodayAssignments] = useState([]);
  const [reportRecords, setReportRecords] = useState([]);
  const [startDate, setStartDate] = useState(() => new Date(Date.now() - 30 * 86400000).toISOString().slice(0, 10));
  const [endDate, setEndDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (hasEmployeeProfile) {
        const today = new Date().toISOString().slice(0, 10);
        const [mine, todayRoster] = await Promise.all([
          attendanceApi.my({}),
          schedulingApi.roster({ startDate: today, endDate: today }),
        ]);
        setMyRecords(mine);
        setTodayAssignments(todayRoster);
      }
      if (isManagerOrAdmin) {
        const rep = await attendanceApi.report({ startDate, endDate });
        setReportRecords(rep);
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [hasEmployeeProfile, isManagerOrAdmin, startDate, endDate]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleCheckIn = async (assignmentId) => {
    try {
      await attendanceApi.checkIn({ shiftAssignmentId: assignmentId });
      showToast('Checked in!', 'success');
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleCheckOut = async (assignmentId) => {
    try {
      await attendanceApi.checkOut({ shiftAssignmentId: assignmentId });
      showToast('Checked out and worked hours recorded!', 'success');
      loadData();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const exportCsv = (rows) => {
    const header = 'EmployeeCode,EmployeeName,Department,Date,Shift,CheckIn,CheckOut,WorkedMinutes,Late,EarlyDeparture,Status\n';
    const body = rows
      .map((r) =>
        [
          r.employeeCode,
          `"${r.employeeName}"`,
          `"${r.departmentName}"`,
          r.attendanceDate,
          `"${r.shiftName}"`,
          r.checkInTime || '',
          r.checkOutTime || '',
          r.workedMinutes,
          r.isLate,
          r.isEarlyDeparture,
          r.status,
        ].join(',')
      )
      .join('\n');
    const blob = new Blob([header + body], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `attendance-report-${startDate}-to-${endDate}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const activeList = tab === 'my' ? myRecords : reportRecords;

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Attendance Management</h1>
          <p className="page-subtitle">Shift-linked check-in/check-out with late arrival &amp; early departure detection</p>
        </div>
        {isManagerOrAdmin && tab === 'report' && reportRecords.length > 0 && (
          <button className="btn btn-secondary" onClick={() => exportCsv(reportRecords)}>
            <Download size={16} /> Export CSV Report
          </button>
        )}
      </div>

      {hasEmployeeProfile && todayAssignments.length > 0 && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Today&apos;s Assigned Shift Actions</h3>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {todayAssignments.map((a) => (
              <div key={a.assignmentId} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10, padding: 12, borderRadius: 10, background: 'var(--bg-subtle)', border: '1px solid var(--border-color)' }}>
                <div>
                  <div style={{ fontWeight: 600 }}>{a.shiftName}</div>
                  <div style={{ fontSize: '0.82rem', color: 'var(--text-muted)' }}>
                    {a.shiftDate} • {a.startTime.slice(0, 5)} - {a.endTime.slice(0, 5)}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button className="btn btn-success btn-sm" onClick={() => handleCheckIn(a.assignmentId)}>
                    <LogIn size={14} /> Check In
                  </button>
                  <button className="btn btn-secondary btn-sm" onClick={() => handleCheckOut(a.assignmentId)}>
                    <LogOut size={14} /> Check Out
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      <div className="card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12, marginBottom: 16 }}>
          <div className="tabs" style={{ borderBottom: 'none', paddingBottom: 0 }}>
            {hasEmployeeProfile && (
              <button className={`tab-btn ${tab === 'my' ? 'active' : ''}`} onClick={() => setTab('my')}>
                My Attendance History
              </button>
            )}
            {isManagerOrAdmin && (
              <button className={`tab-btn ${tab === 'report' ? 'active' : ''}`} onClick={() => setTab('report')}>
                Monthly Attendance Report
              </button>
            )}
          </div>

          {tab === 'report' && (
            <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
              <input type="date" className="form-control" style={{ width: 155 }} value={startDate} onChange={(e) => setStartDate(e.target.value)} />
              <span>to</span>
              <input type="date" className="form-control" style={{ width: 155 }} value={endDate} onChange={(e) => setEndDate(e.target.value)} />
            </div>
          )}
        </div>

        {error && <ErrorState message={error} onRetry={loadData} />}

        {loading ? (
          <SkeletonRows count={4} />
        ) : activeList.length === 0 ? (
          <EmptyState icon={Clock} title="No attendance records yet" description="Check-ins and check-outs for scheduled shifts will appear here." />
        ) : (
          <div className="table-wrapper">
            <table className="data-table responsive-table">
              <thead>
                <tr>
                  <th>Date</th>
                  {tab === 'report' && <th>Employee</th>}
                  <th>Shift</th>
                  <th>Check-In</th>
                  <th>Check-Out</th>
                  <th>Worked</th>
                  <th>Punctuality</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {activeList.map((r) => (
                  <tr key={r.id}>
                    <td data-label="Date">{r.attendanceDate}</td>
                    {tab === 'report' && (
                      <td data-label="Employee"><strong>{r.employeeName}</strong> ({r.employeeCode})</td>
                    )}
                    <td data-label="Shift">{r.shiftName}</td>
                    <td data-label="Check-In">{r.checkInTime ? r.checkInTime.replace('T', ' ').slice(0, 16) : '-'}</td>
                    <td data-label="Check-Out">{r.checkOutTime ? r.checkOutTime.replace('T', ' ').slice(0, 16) : '-'}</td>
                    <td data-label="Worked">{(r.workedMinutes / 60).toFixed(2)}h</td>
                    <td data-label="Punctuality">
                      {r.isLate ? (
                        <span className="badge badge-warning">Late {r.lateMinutes}m</span>
                      ) : (
                        <span className="badge badge-success">On Time</span>
                      )}
                      {r.isEarlyDeparture && (
                        <span className="badge badge-danger" style={{ marginLeft: 4 }}>Early -{r.earlyDepartureMinutes}m</span>
                      )}
                    </td>
                    <td data-label="Status"><StatusBadge value={r.status} /></td>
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
