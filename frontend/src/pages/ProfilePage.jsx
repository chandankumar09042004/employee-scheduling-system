import React, { useCallback, useEffect, useState } from 'react';
import { KeyRound, Save, UserCircle } from 'lucide-react';
import { authApi, employeeApi, getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { ErrorState, SkeletonRows } from '../components/UIPrimitives';

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

export default function ProfilePage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const hasEmployeeProfile = Boolean(user?.employeeId);

  const [profile, setProfile] = useState(null);
  const [phoneNumber, setPhoneNumber] = useState('');
  const [shiftPreference, setShiftPreference] = useState('ANY');
  const [profilePictureUrl, setProfilePictureUrl] = useState('');
  const [availabilities, setAvailabilities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (hasEmployeeProfile) {
        const emp = await employeeApi.me();
        setProfile(emp);
        setPhoneNumber(emp.phoneNumber || '');
        setShiftPreference(emp.shiftPreference || 'ANY');
        setProfilePictureUrl(emp.profilePictureUrl || '');
        const map = {};
        (emp.availabilities || []).forEach((a) => { map[a.dayOfWeek] = a; });
        setAvailabilities(
          DAYS.map((d) => map[d] || { dayOfWeek: d, isAvailable: true, preferredShiftType: 'ANY' })
        );
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [hasEmployeeProfile]);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    try {
      await employeeApi.updateMe({ phoneNumber, shiftPreference, profilePictureUrl, availabilities });
      showToast('Profile and availability updated!', 'success');
      loadProfile();
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    try {
      await authApi.changePassword({ currentPassword, newPassword });
      showToast('Password changed successfully!', 'success');
      setCurrentPassword('');
      setNewPassword('');
    } catch (err) {
      showToast(getErrorMessage(err), 'error');
    }
  };

  if (loading && hasEmployeeProfile) return <SkeletonRows count={4} />;
  if (error) return <ErrorState message={error} onRetry={loadProfile} />;

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">My Profile &amp; Security</h1>
          <p className="page-subtitle">Manage your shift preferences, weekly availability, and account credentials</p>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <UserCircle size={18} color="var(--accent)" /> Account Details
            </h3>
          </div>
          <div style={{ display: 'grid', gap: 8, marginBottom: 16, fontSize: '0.9rem' }}>
            <div><strong>Name:</strong> {user?.fullName}</div>
            <div><strong>Email:</strong> {user?.email}</div>
            <div><strong>Role:</strong> {user?.role}</div>
            <div><strong>Department:</strong> {user?.departmentName}</div>
            {profile && (
              <>
                <div><strong>Employee Code:</strong> {profile.employeeCode}</div>
                <div><strong>Weekly Working Hours Cap:</strong> {profile.weeklyWorkingHours}h</div>
                <div><strong>Skills:</strong> {(profile.skills || []).map((s) => s.skillName).join(', ') || 'None'}</div>
              </>
            )}
          </div>

          {hasEmployeeProfile && (
            <form onSubmit={handleSaveProfile} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div className="form-grid">
                <div className="form-group">
                  <label className="form-label">Phone Number</label>
                  <input className="form-control" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} />
                </div>
                <div className="form-group">
                  <label className="form-label">Preferred Shift</label>
                  <select className="form-control" value={shiftPreference} onChange={(e) => setShiftPreference(e.target.value)}>
                    <option value="ANY">ANY</option>
                    <option value="MORNING">MORNING</option>
                    <option value="EVENING">EVENING</option>
                    <option value="NIGHT">NIGHT</option>
                    <option value="GENERAL">GENERAL</option>
                  </select>
                </div>
              </div>

              <div className="form-group">
                <label className="form-label">Profile Picture URL</label>
                <input
                  type="url"
                  className="form-control"
                  placeholder="https://example.com/avatar.png"
                  value={profilePictureUrl}
                  onChange={(e) => setProfilePictureUrl(e.target.value)}
                />
              </div>

              <div>
                <div className="form-label" style={{ marginBottom: 8 }}>Weekly Availability</div>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 8 }}>
                  {availabilities.map((slot, idx) => (
                    <label key={slot.dayOfWeek} style={{ display: 'flex', alignItems: 'center', gap: 8, padding: 8, borderRadius: 8, border: '1px solid var(--border-color)', fontSize: '0.82rem' }}>
                      <input
                        type="checkbox"
                        checked={slot.isAvailable}
                        onChange={(e) => {
                          const next = [...availabilities];
                          next[idx] = { ...slot, isAvailable: e.target.checked };
                          setAvailabilities(next);
                        }}
                      />
                      <span>{slot.dayOfWeek.slice(0, 3)}</span>
                    </label>
                  ))}
                </div>
              </div>

              <button type="submit" className="btn btn-primary" style={{ alignSelf: 'flex-start' }}>
                <Save size={16} /> Save Preferences
              </button>
            </form>
          )}
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <KeyRound size={18} color="var(--accent)" /> Change Password
            </h3>
          </div>
          <form onSubmit={handleChangePassword} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-group">
              <label className="form-label">Current Password *</label>
              <input type="password" className="form-control" required value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
            </div>
            <div className="form-group">
              <label className="form-label">New Password (min 8 characters) *</label>
              <input type="password" className="form-control" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" style={{ alignSelf: 'flex-start' }}>
              Update Password
            </button>
          </form>
        </div>
      </div>
    </>
  );
}
