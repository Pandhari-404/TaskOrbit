import React, { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Orbit } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { getApiError } from '../../api/client';
import { BUSINESS_CATEGORIES, INDIAN_STATES } from '../../lib/format';
import { Button, Field, inputClass } from '../../components/ui';

const schema = z.object({
  companyName: z.string().min(2, 'Company name is required'),
  ownerName: z.string().min(2, 'Owner name is required'),
  email: z.string().email('Enter a valid email address'),
  mobileNumber: z.string().regex(/^[0-9+\-\s]{10,15}$/, 'Enter a valid mobile number'),
  password: z.string().min(8, 'Password must be at least 8 characters'),
  businessCategory: z.string().min(2, 'Select a business category'),
  gstin: z.string().optional(),
  businessAddress: z.string().min(5, 'Enter complete business address'),
  city: z.string().min(2, 'City is required'),
  state: z.string().min(2, 'State is required'),
  pinCode: z.string().regex(/^[1-9][0-9]{5}$/, 'Enter a valid 6-digit Indian PIN code'),
  planCode: z.string().default('FREE'),
});
type FormData = z.infer<typeof schema>;

export const RegisterCompanyPage: React.FC = () => {
  const [params] = useSearchParams();
  const { registerCompany } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [loading, setLoading] = useState(false);

  const { register, handleSubmit, formState: { errors } } = useForm<FormData>({
    resolver: zodResolver(schema),
    defaultValues: {
      businessCategory: 'AC & HVAC Services',
      state: 'Maharashtra',
      planCode: params.get('plan') || 'FREE',
    },
  });

  const onSubmit = async (values: FormData) => {
    setLoading(true);
    try {
      await registerCompany(values);
      toast.success('Workspace created! Let’s complete your onboarding.');
      navigate('/onboarding');
    } catch (err) {
      toast.error(getApiError(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 py-10 px-4">
      <div className="max-w-2xl mx-auto">
        <Link to="/" className="flex items-center justify-center gap-2 mb-6">
          <div className="w-9 h-9 rounded-lg bg-brand-600 text-white flex items-center justify-center shadow-sm">
            <Orbit className="w-5 h-5" />
          </div>
          <span className="font-bold text-xl tracking-tight text-slate-900">TaskOrbit</span>
        </Link>

        <div className="bg-white rounded-xl border border-slate-200 shadow-card p-6 sm:p-8">
          <h1 className="text-xl font-semibold text-slate-900">Register your service company</h1>
          <p className="text-xs text-slate-500 mt-1">
            Creates your isolated multi-tenant workspace, default IST/GST settings, and owner account.
          </p>

          <form onSubmit={handleSubmit(onSubmit)} className="mt-6 grid sm:grid-cols-2 gap-4">
            <Field label="Company Name" required error={errors.companyName?.message}>
              <input {...register('companyName')} className={inputClass} placeholder="Parbhani Home Services" />
            </Field>
            <Field label="Owner Name" required error={errors.ownerName?.message}>
              <input {...register('ownerName')} className={inputClass} placeholder="Rajesh Deshmukh" />
            </Field>
            <Field label="Work Email" required error={errors.email?.message}>
              <input type="email" {...register('email')} className={inputClass} placeholder="owner@company.in" />
            </Field>
            <Field label="Mobile Number" required error={errors.mobileNumber?.message}>
              <input {...register('mobileNumber')} className={inputClass} placeholder="9822012345" />
            </Field>
            <Field label="Password" required error={errors.password?.message}>
              <input type="password" {...register('password')} className={inputClass} placeholder="Min. 8 characters" />
            </Field>
            <Field label="Business Category" required error={errors.businessCategory?.message}>
              <select {...register('businessCategory')} className={inputClass}>
                {BUSINESS_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </Field>
            <Field label="GSTIN (Optional)" hint="Required only if GST registered">
              <input {...register('gstin')} className={inputClass} placeholder="27AABCP1234F1Z5" />
            </Field>
            <Field label="Starting Plan">
              <select {...register('planCode')} className={inputClass}>
                <option value="FREE">Free (Up to 3 techs)</option>
                <option value="STARTER">Starter (14-day trial)</option>
                <option value="PROFESSIONAL">Professional (14-day trial)</option>
                <option value="ENTERPRISE">Enterprise (14-day trial)</option>
              </select>
            </Field>
            <div className="sm:col-span-2">
              <Field label="Business Address" required error={errors.businessAddress?.message}>
                <input {...register('businessAddress')} className={inputClass} placeholder="Shop 12, Station Road, Near Shivaji Chowk" />
              </Field>
            </div>
            <Field label="City" required error={errors.city?.message}>
              <input {...register('city')} className={inputClass} placeholder="Parbhani" />
            </Field>
            <Field label="State" required error={errors.state?.message}>
              <select {...register('state')} className={inputClass}>
                {INDIAN_STATES.map((s) => <option key={s} value={s}>{s}</option>)}
              </select>
            </Field>
            <Field label="PIN Code" required error={errors.pinCode?.message}>
              <input {...register('pinCode')} className={inputClass} placeholder="431401" maxLength={6} />
            </Field>

            <div className="sm:col-span-2 pt-2">
              <Button type="submit" className="w-full" size="lg" loading={loading}>
                Create Workspace & Continue
              </Button>
            </div>
          </form>

          <p className="text-xs text-center text-slate-500 mt-5">
            Already have a workspace?{' '}
            <Link to="/login" className="font-medium text-brand-600 hover:text-brand-700">Sign in</Link>
          </p>
        </div>
      </div>
    </div>
  );
};
