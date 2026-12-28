import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Orbit } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { getApiError } from '../../api/client';
import { Button, Field, inputClass } from '../../components/ui';

const schema = z.object({
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(6, 'Password is required'),
});
type FormData = z.infer<typeof schema>;

const DEMO_ACCOUNTS = [
  { role: 'Company Owner', email: 'owner@parbhaniservices.in', pwd: 'Demo@1234' },
  { role: 'Dispatcher', email: 'dispatcher@parbhaniservices.in', pwd: 'Demo@1234' },
  { role: 'Technician', email: 'tech.amit@parbhaniservices.in', pwd: 'Demo@1234' },
  { role: 'Customer', email: 'customer@parbhaniservices.in', pwd: 'Demo@1234' },
  { role: 'Super Admin', email: 'superadmin@taskorbit.in', pwd: 'Admin@1234' },
];

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [submitting, setSubmitting] = useState(false);

  const { register, handleSubmit, setValue, formState: { errors } } = useForm<FormData>({
    resolver: zodResolver(schema),
  });

  const onSubmit = async (values: FormData) => {
    setSubmitting(true);
    try {
      const profile = await login(values.email, values.password);
      toast.success(`Welcome back, ${profile.fullName}!`);
      if (profile.roles.includes('SUPER_ADMIN')) navigate('/platform');
      else if (profile.roles.includes('TECHNICIAN') && !profile.roles.includes('ADMIN') && !profile.roles.includes('COMPANY_OWNER')) navigate('/tech');
      else if (profile.roles.includes('CUSTOMER') && !profile.roles.includes('ADMIN') && !profile.roles.includes('COMPANY_OWNER')) navigate('/portal');
      else if (profile.company && !profile.company.onboardingCompleted && profile.roles.includes('COMPANY_OWNER')) navigate('/onboarding');
      else navigate('/dashboard');
    } catch (err) {
      toast.error(getApiError(err, 'Invalid email or password.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col justify-center py-10 px-4">
      <div className="max-w-md w-full mx-auto">
        <Link to="/" className="flex items-center justify-center gap-2 mb-6">
          <div className="w-9 h-9 rounded-lg bg-brand-600 text-white flex items-center justify-center shadow-sm">
            <Orbit className="w-5 h-5" />
          </div>
          <span className="font-bold text-xl tracking-tight text-slate-900">TaskOrbit</span>
        </Link>

        <div className="bg-white rounded-xl border border-slate-200 shadow-card p-6 sm:p-7">
          <h1 className="text-lg font-semibold text-slate-900">Sign in to your workspace</h1>
          <p className="text-xs text-slate-500 mt-1">Manage every service. Track every task. Grow your business.</p>

          <form onSubmit={handleSubmit(onSubmit)} className="mt-5 space-y-4">
            <Field label="Work Email" required error={errors.email?.message}>
              <input type="email" {...register('email')} className={inputClass} placeholder="name@company.in" />
            </Field>
            <Field label="Password" required error={errors.password?.message}>
              <input type="password" {...register('password')} className={inputClass} placeholder="••••••••" />
            </Field>
            <div className="flex justify-end">
              <Link to="/forgot-password" className="text-xs font-medium text-brand-600 hover:text-brand-700">
                Forgot password?
              </Link>
            </div>
            <Button type="submit" className="w-full" size="lg" loading={submitting}>
              Sign in
            </Button>
          </form>

          <p className="text-xs text-center text-slate-500 mt-5">
            New service business?{' '}
            <Link to="/register" className="font-medium text-brand-600 hover:text-brand-700">
              Create your workspace
            </Link>
          </p>
        </div>

        {/* Seeded demo quick-fill */}
        <div className="mt-5 bg-white rounded-xl border border-slate-200/80 p-4">
          <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500 mb-2">
            Demo Accounts (Parbhani Home Services)
          </p>
          <div className="space-y-1.5">
            {DEMO_ACCOUNTS.map((acc) => (
              <button
                key={acc.email}
                type="button"
                onClick={() => {
                  setValue('email', acc.email);
                  setValue('password', acc.pwd);
                }}
                className="w-full flex items-center justify-between text-left px-2.5 py-1.5 rounded-lg hover:bg-slate-50 text-xs transition-colors"
              >
                <span className="font-medium text-slate-700">{acc.role}</span>
                <span className="text-slate-500 font-mono text-[11px]">{acc.email}</span>
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
