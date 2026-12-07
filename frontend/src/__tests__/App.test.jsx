import React from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../context/ToastContext';
import LoginPage from '../pages/LoginPage';
import { EmptyState, StatusBadge } from '../components/UIPrimitives';

vi.mock('../api/client', () => ({
  authApi: {
    login: vi.fn(),
    register: vi.fn(),
    forgotPassword: vi.fn(),
    resetPassword: vi.fn(),
    me: vi.fn(),
  },
  departmentApi: {
    listPublic: vi.fn().mockResolvedValue([{ id: 1, name: 'Engineering & SRE' }]),
  },
  getErrorMessage: (e) => e?.message || 'Error',
}));

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: null,
    token: null,
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
  }),
}));

describe('ShiftFlow Frontend Components', () => {
  it('renders login page with demo quick-fill buttons and mode tabs', async () => {
    render(
      <ThemeProvider>
        <ToastProvider>
          <MemoryRouter>
            <LoginPage />
          </MemoryRouter>
        </ToastProvider>
      </ThemeProvider>
    );

    expect(screen.getByText(/Sign in to ShiftFlow/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Register' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'ENG Manager' }));
    expect(screen.getByPlaceholderText('name@shiftflow.ai').value).toBe('manager.eng@shiftflow.ai');
  });

  it('renders StatusBadge and EmptyState properly', () => {
    render(
      <>
        <StatusBadge value="AI_OPTIMIZED" />
        <EmptyState title="No shifts" description="Schedule empty" />
      </>
    );
    expect(screen.getByText('AI OPTIMIZED')).toBeInTheDocument();
    expect(screen.getByText('No shifts')).toBeInTheDocument();
  });
});
