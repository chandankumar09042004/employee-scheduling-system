import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CalendarCheck2, Cpu, ShieldCheck, Sparkles } from 'lucide-react';
import { authApi, departmentApi, getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';

export default function LoginPage() {
  const { login, register, user } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [mode, setMode] = useState('login'); // login | register | forgot | reset
  const [departments, setDepartments] = useState([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [designation, setDesignation] = useState('');
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');

  useEffect(() => {
    if (user) navigate('/dashboard', { replace: true });
  }, [user, navigate]);

  useEffect(() => {
    departmentApi
      .listPublic()
      .then((list) => {
        setDepartments(list);
        if (list.length > 0) setDepartmentId(String(list[0].id));
      })
      .catch(() => {});
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      if (mode === 'login') {
        await login(email, password);
        showToast('Welcome back to ShiftFlow AI!', 'success');
        navigate('/dashboard');
      } else if (mode === 'register') {
        const regRes = await register({
          fullName,
          email,
          password,
          phoneNumber,
          departmentId: Number(departmentId),
          designation,
        });
        showToast(
          regRes?.message || 'Registration successful! Please sign in with your email and password.',
          'success',
          'Account Created'
        );
        setPassword('');
        setMode('login');
      } else if (mode === 'forgot') {
        const res = await authApi.forgotPassword({ email });
        showToast(res.message, 'info', 'Reset Token Generated');
        if (res.resetTokenPreview) {
          setResetToken(res.resetTokenPreview);
          setMode('reset');
        }
      } else if (mode === 'reset') {
        await authApi.resetPassword({ token: resetToken, newPassword });
        showToast('Password updated! Please sign in.', 'success');
        setMode('login');
      }
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const quickFill = (demoEmail, demoPass) => {
    setMode('login');
    setEmail(demoEmail);
    setPassword(demoPass);
    setError('');
  };

  return (
    <div className="auth-wrapper">
      <section className="auth-hero">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 40 }}>
            <div className="brand-logo" style={{ width: 44, height: 44, fontSize: '1.1rem' }}>SF</div>
            <div>
              <div style={{ fontSize: '1.25rem', fontWeight: 800 }}>ShiftFlow AI</div>
              <div style={{ fontSize: '0.82rem', color: '#94a3b8' }}>Intelligent Workforce &amp; Roster OS</div>
            </div>
          </div>

          <h1 style={{ fontSize: '2.35rem', fontWeight: 800, lineHeight: 1.15, marginBottom: 18 }}>
            Constraint-Optimized Shift Scheduling Built for Modern Teams
          </h1>
          <p style={{ color: '#cbd5e1', fontSize: '1rem', maxWidth: 520, marginBottom: 32 }}>
            Eliminate manual roster conflicts, balance night shifts fairly, respect approved leaves, and publish
            real-time schedules powered by Google OR-Tools CP-SAT.
          </p>

          <div style={{ display: 'grid', gap: 16, maxWidth: 480 }}>
            <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
              <Cpu size={20} color="#38bdf8" />
              <span>Google OR-Tools CP-SAT Solver with infeasibility diagnostics</span>
            </div>
            <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
              <ShieldCheck size={20} color="#34d399" />
              <span>Strict JWT &amp; RBAC scoping across Admin, Manager &amp; Employee</span>
            </div>
            <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
              <CalendarCheck2 size={20} color="#a78bfa" />
              <span>Automated swap validation, leave tracking &amp; attendance check-in</span>
            </div>
          </div>
        </div>

        <div style={{ fontSize: '0.82rem', color: '#94a3b8' }}>
          Spring Boot 3 • Java 21 • MySQL 8 • FastAPI + OR-Tools • React
        </div>
      </section>

      <section className="auth-panel">
        <div className="auth-card">
          <div style={{ marginBottom: 20 }}>
            <h2 style={{ fontSize: '1.45rem', fontWeight: 700, marginBottom: 4 }}>
              {mode === 'login' && 'Sign in to ShiftFlow'}
              {mode === 'register' && 'Create Employee Account'}
              {mode === 'forgot' && 'Reset Your Password'}
              {mode === 'reset' && 'Set New Password'}
            </h2>
            <p style={{ color: 'var(--text-muted)', fontSize: '0.88rem' }}>
              {mode === 'login' && 'Enter your corporate credentials to access your workspace.'}
              {mode === 'register' && 'Register as an employee under an existing department.'}
              {mode === 'forgot' && 'Generate a time-limited password reset token.'}
              {mode === 'reset' && 'Enter your reset token and choose a new password.'}
            </p>
          </div>

          <div className="tabs" style={{ marginBottom: 18 }}>
            <button type="button" className={`tab-btn ${mode === 'login' ? 'active' : ''}`} onClick={() => { setMode('login'); setError(''); }}>
              Login
            </button>
            <button type="button" className={`tab-btn ${mode === 'register' ? 'active' : ''}`} onClick={() => { setMode('register'); setError(''); }}>
              Register
            </button>
            <button type="button" className={`tab-btn ${mode === 'forgot' || mode === 'reset' ? 'active' : ''}`} onClick={() => { setMode('forgot'); setError(''); }}>
              Forgot Password
            </button>
          </div>

          {error && (
            <div style={{ padding: '10px 12px', borderRadius: 8, background: 'var(--danger-soft)', color: 'var(--danger)', fontSize: '0.85rem', marginBottom: 14 }}>
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            {mode === 'register' && (
              <>
                <div className="form-group">
                  <label className="form-label">Full Name</label>
                  <input className="form-control" required value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Jane Doe" />
                </div>
                <div className="form-grid">
                  <div className="form-group">
                    <label className="form-label">Department</label>
                    <select className="form-control" required value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
                      {departments.map((d) => (
                        <option key={d.id} value={d.id}>{d.name}</option>
                      ))}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label">Designation</label>
                    <input className="form-control" value={designation} onChange={(e) => setDesignation(e.target.value)} placeholder="Operations Specialist" />
                  </div>
                </div>
                <div className="form-group">
                  <label className="form-label">Phone Number</label>
                  <input className="form-control" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} placeholder="+1-555-0199" />
                </div>
              </>
            )}

            {mode !== 'reset' && (
              <div className="form-group">
                <label className="form-label">Work Email</label>
                <input
                  type="email"
                  className="form-control"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@shiftflow.ai"
                />
              </div>
            )}

            {(mode === 'login' || mode === 'register') && (
              <div className="form-group">
                <label className="form-label">Password</label>
                <input
                  type="password"
                  className="form-control"
                  required
                  minLength={8}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                />
              </div>
            )}

            {mode === 'reset' && (
              <>
                <div className="form-group">
                  <label className="form-label">Reset Token</label>
                  <input className="form-control" required value={resetToken} onChange={(e) => setResetToken(e.target.value)} />
                </div>
                <div className="form-group">
                  <label className="form-label">New Password</label>
                  <input type="password" className="form-control" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} />
                </div>
              </>
            )}

            <button className="btn btn-primary" type="submit" disabled={submitting} style={{ marginTop: 4 }}>
              {submitting ? 'Please wait...' : mode === 'login' ? 'Sign In' : mode === 'register' ? 'Create Account' : mode === 'forgot' ? 'Generate Reset Token' : 'Reset Password'}
            </button>
          </form>

          <div style={{ marginTop: 22, paddingTop: 16, borderTop: '1px solid var(--border-color)' }}>
            <div style={{ fontSize: '0.76rem', color: 'var(--text-muted)', marginBottom: 8, display: 'flex', alignItems: 'center', gap: 6 }}>
              <Sparkles size={14} /> Quick-fill seeded accounts (stored in MySQL):
            </div>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => quickFill('admin@shiftflow.ai', 'Admin@12345')}>
                Admin
              </button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => quickFill('manager.eng@shiftflow.ai', 'Manager@123')}>
                ENG Manager
              </button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => quickFill('aarav.patel@shiftflow.ai', 'Employee@123')}>
                Employee
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
