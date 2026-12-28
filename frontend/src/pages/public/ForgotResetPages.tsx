import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Orbit, CheckCircle2 } from 'lucide-react';
import { api, getApiError } from '../../api/client';
import { useToast } from '../../context/ToastContext';
import { Button, Field, inputClass } from '../../components/ui';

export const ForgotPasswordPage: React.FC = () => {
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [loading, setLoading] = useState(false);
  const toast = useToast();

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      await api.post('/auth/forgot-password', { email });
      setSent(true);
      toast.success('Reset instructions sent if account exists.');
    } catch (err) {
      toast.error(getApiError(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
      <div className="max-w-md w-full bg-white rounded-xl border border-slate-200 p-6 shadow-card">
        <Link to="/" className="flex items-center gap-2 mb-4 font-bold text-slate-900">
          <Orbit className="w-5 h-5 text-brand-600" /> TaskOrbit
        </Link>
        <h1 className="text-lg font-semibold">Reset your password</h1>
        {sent ? (
          <div className="mt-4 text-sm text-slate-600 space-y-3">
            <p>If an account exists for <strong>{email}</strong>, password reset instructions have been issued.</p>
            <Link to="/reset-password" className="text-brand-600 font-medium text-xs hover:underline">Have a reset token? Reset password →</Link>
          </div>
        ) : (
          <form onSubmit={submit} className="mt-4 space-y-4">
            <Field label="Registered Email" required>
              <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} className={inputClass} placeholder="you@company.in" />
            </Field>
            <Button type="submit" loading={loading} className="w-full">Send Reset Instructions</Button>
          </form>
        )}
        <p className="mt-4 text-xs text-slate-500"><Link to="/login" className="text-brand-600 hover:underline">Back to sign in</Link></p>
      </div>
    </div>
  );
};

export const ResetPasswordPage: React.FC = () => {
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') || '');
  const [newPassword, setNewPassword] = useState('');
  const [done, setDone] = useState(false);
  const [loading, setLoading] = useState(false);
  const toast = useToast();

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      await api.post('/auth/reset-password', { token, newPassword });
      setDone(true);
      toast.success('Password updated. Please sign in.');
    } catch (err) {
      toast.error(getApiError(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
      <div className="max-w-md w-full bg-white rounded-xl border border-slate-200 p-6 shadow-card">
        <h1 className="text-lg font-semibold">Set a new password</h1>
        {done ? (
          <div className="mt-4 space-y-3 text-sm text-emerald-700 flex flex-col items-start">
            <div className="flex items-center gap-2"><CheckCircle2 className="w-4 h-4" /> Password reset successful.</div>
            <Link to="/login" className="text-brand-600 font-medium text-xs hover:underline">Proceed to login →</Link>
          </div>
        ) : (
          <form onSubmit={submit} className="mt-4 space-y-4">
            <Field label="Reset Token" required>
              <input required value={token} onChange={(e) => setToken(e.target.value)} className={inputClass} />
            </Field>
            <Field label="New Password" required hint="Minimum 8 characters">
              <input type="password" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={inputClass} />
            </Field>
            <Button type="submit" loading={loading} className="w-full">Reset Password</Button>
          </form>
        )}
      </div>
    </div>
  );
};

export const VerifyEmailPage: React.FC = () => {
  const [params] = useSearchParams();
  const [status, setStatus] = useState<'idle' | 'ok' | 'err'>('idle');
  const [msg, setMsg] = useState('Click below to verify your email address.');
  const token = params.get('token') || '';

  const verify = async () => {
    try {
      await api.get('/auth/verify-email', { params: { token } });
      setStatus('ok');
      setMsg('Your email address has been verified.');
    } catch (err) {
      setStatus('err');
      setMsg(getApiError(err));
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
      <div className="max-w-md w-full bg-white rounded-xl border border-slate-200 p-6 text-center shadow-card">
        <h1 className="text-lg font-semibold">Email Verification</h1>
        <p className={`mt-2 text-sm ${status === 'err' ? 'text-red-600' : 'text-slate-600'}`}>{msg}</p>
        {status !== 'ok' && token && <Button className="mt-4" onClick={verify}>Verify Email</Button>}
        <div className="mt-4"><Link to="/login" className="text-xs text-brand-600 font-medium">Back to Sign in</Link></div>
      </div>
    </div>
  );
};
