import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LandingPage } from '../pages/public/LandingPage';
import { LoginPage } from '../pages/public/LoginPage';
import { formatINR, humanizeStatus, statusColor } from '../lib/format';
import { AuthProvider } from '../context/AuthContext';
import { ToastProvider } from '../context/ToastContext';

function wrap(ui: React.ReactNode) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>{ui}</MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>
  );
}

describe('TaskOrbit formatting utilities', () => {
  it('formats INR amounts with Indian grouping', () => {
    expect(formatINR(125000)).toContain('1,25,000');
    expect(formatINR(599)).toContain('599');
  });

  it('humanizes workflow statuses cleanly', () => {
    expect(humanizeStatus('IN_PROGRESS')).toBe('In Progress');
    expect(statusColor('COMPLETED')).toContain('emerald');
    expect(statusColor('URGENT')).toContain('red');
  });
});

describe('Public pages', () => {
  it('renders TaskOrbit landing page tagline and CTAs', () => {
    wrap(<LandingPage />);
    expect(screen.getByText(/Manage Every Service/i)).toBeInTheDocument();
    expect(screen.getByText(/Create Company Workspace/i)).toBeInTheDocument();
  });

  it('renders login page with demo accounts helper', () => {
    wrap(<LoginPage />);
    expect(screen.getByText(/Sign in to your workspace/i)).toBeInTheDocument();
    expect(screen.getByText(/owner@parbhaniservices\.in/i)).toBeInTheDocument();
  });
});
