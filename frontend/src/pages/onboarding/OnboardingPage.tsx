import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { CheckCircle2, ArrowRight, Grid3X3, Wrench, Users, Settings } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { api, getApiError } from '../../api/client';
import { useToast } from '../../context/ToastContext';
import { Button, Card } from '../../components/ui';

export const OnboardingPage: React.FC = () => {
  const { user, refreshProfile } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [loading, setLoading] = useState(false);

  const steps = [
    { icon: Grid3X3, title: 'Add your service catalog', desc: 'Define AC, plumbing, electrical, or custom services with GST rates.', to: '/services' },
    { icon: Wrench, title: 'Add technicians & skills', desc: 'Create field technician accounts with PIN codes served.', to: '/technicians' },
    { icon: Users, title: 'Import or add customers', desc: 'Set up individual and business customer profiles.', to: '/customers' },
    { icon: Settings, title: 'Configure GST & invoice prefix', desc: 'Set working hours, UPI ID, invoice terms, and tax rules.', to: '/settings' },
  ];

  const finish = async () => {
    setLoading(true);
    try {
      await api.post('/companies/complete-onboarding');
      await refreshProfile();
      toast.success('Workspace onboarding completed!');
      navigate('/dashboard');
    } catch (err) {
      toast.error(getApiError(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="max-w-3xl mx-auto py-8 px-4">
      <div className="mb-6">
        <span className="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-700 bg-emerald-50 px-2.5 py-1 rounded-full ring-1 ring-emerald-200">
          <CheckCircle2 className="w-3.5 h-3.5" /> Workspace Created
        </span>
        <h1 className="text-2xl font-bold text-slate-900 mt-3">Welcome to {user?.company?.name ?? 'TaskOrbit'}</h1>
        <p className="text-sm text-slate-600 mt-1">
          Complete these quick setup steps or jump straight into your live dashboard.
        </p>
      </div>

      <div className="grid sm:grid-cols-2 gap-4">
        {steps.map((s) => {
          const Icon = s.icon;
          return (
            <Card key={s.title} className="p-5 flex flex-col">
              <div className="w-9 h-9 rounded-lg bg-brand-50 text-brand-600 flex items-center justify-center mb-3">
                <Icon className="w-4 h-4" />
              </div>
              <h2 className="text-sm font-semibold text-slate-900">{s.title}</h2>
              <p className="text-xs text-slate-500 mt-1 flex-1">{s.desc}</p>
              <Link to={s.to} className="mt-4 inline-flex items-center gap-1 text-xs font-medium text-brand-600 hover:text-brand-700">
                Open module <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </Card>
          );
        })}
      </div>

      <div className="mt-6 flex justify-end gap-3">
        <Button loading={loading} onClick={finish} size="lg">
          Complete Onboarding & Open Dashboard
          <ArrowRight className="w-4 h-4" />
        </Button>
      </div>
    </div>
  );
};
