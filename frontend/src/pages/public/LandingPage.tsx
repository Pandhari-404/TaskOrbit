import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Orbit, ArrowRight, CheckCircle2, Wrench, CalendarDays, Radio, FileText,
  Smartphone, BarChart3, ShieldCheck, Package, IndianRupee, MapPin,
} from 'lucide-react';
import { api, unwrap } from '../../api/client';
import { PlanDto } from '../../types';
import { formatINR } from '../../lib/format';

const INDUSTRIES = [
  'AC & HVAC Service', 'Plumbing', 'Electrical Services', 'Home Appliance Repair',
  'Cleaning & Maintenance', 'Pest Control', 'Solar Installation', 'IT Hardware Repair',
];

const FEATURES = [
  { icon: Radio, title: 'Smart Dispatch Center', desc: 'Assign the right technician based on skills, workload, availability, and PIN code coverage.' },
  { icon: Smartphone, title: 'Technician Mobile PWA', desc: 'Offline-ready field app with live status updates, before/after photos, notes, and materials.' },
  { icon: FileText, title: 'Configurable GST Billing', desc: 'Generate CGST/SGST or IGST tax invoices with FY numbering sequences and instant PDF downloads.' },
  { icon: IndianRupee, title: 'Razorpay & UPI Ready', desc: 'Collect payments securely with server-side HMAC signature verification, receipts, and cash logs.' },
  { icon: Package, title: 'Inventory Control', desc: 'Track spare parts, low-stock alerts, suppliers, and transactional deductions per job.' },
  { icon: CalendarDays, title: 'IST Scheduling', desc: 'Conflict-free daily, weekly, and technician-wise scheduling built for Asia/Kolkata.' },
  { icon: MapPin, title: 'Consent-Gated Maps', desc: 'Google Maps integration with navigation links and DPDP-aligned employee location consent.' },
  { icon: BarChart3, title: 'Real-Time Analytics', desc: 'Live revenue, technician performance, completion rate, and CSV/PDF report exports.' },
];

export const LandingPage: React.FC = () => {
  const { data: plans } = useQuery({
    queryKey: ['public-plans'],
    queryFn: () => unwrap<PlanDto[]>(api.get('/subscriptions/plans')),
  });

  return (
    <div className="min-h-screen bg-white text-slate-900">
      {/* Header */}
      <header className="sticky top-0 z-30 bg-white/95 backdrop-blur border-b border-slate-200/80">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2">
            <div className="w-8 h-8 rounded-lg bg-brand-600 text-white flex items-center justify-center">
              <Orbit className="w-4 h-4" />
            </div>
            <span className="font-bold text-lg tracking-tight">TaskOrbit</span>
          </Link>
          <div className="flex items-center gap-3">
            <Link to="/login" className="text-sm font-medium text-slate-600 hover:text-slate-900 px-3 py-2">
              Sign in
            </Link>
            <Link
              to="/register"
              className="inline-flex items-center gap-1.5 bg-brand-600 hover:bg-brand-700 text-white text-sm font-medium px-4 py-2 rounded-lg shadow-sm"
            >
              Start Free Trial
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>
        </div>
      </header>

      {/* Hero */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-16 lg:py-24 grid lg:grid-cols-2 gap-12 items-center">
        <div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-50 text-brand-700 px-3 py-1 text-xs font-medium ring-1 ring-brand-200">
            Built for Indian Field Service Teams
          </span>
          <h1 className="mt-4 text-4xl sm:text-5xl font-bold tracking-tight text-slate-900 leading-[1.1]">
            Manage Every Service. Track Every Task. Grow Your Business.
          </h1>
          <p className="mt-5 text-base sm:text-lg text-slate-600 leading-relaxed">
            TaskOrbit is the multi-tenant Field Service Management & Operations SaaS platform powering
            booking, smart technician dispatch, mobile execution, GST billing, Razorpay/UPI collection,
            and live analytics inside one isolated workspace.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link
              to="/register"
              className="inline-flex items-center gap-2 bg-brand-600 hover:bg-brand-700 text-white font-medium px-5 py-3 rounded-lg text-sm shadow-sm"
            >
              Create Company Workspace
              <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              to="/login"
              className="inline-flex items-center gap-2 bg-white hover:bg-slate-50 border border-slate-300 text-slate-700 font-medium px-5 py-3 rounded-lg text-sm"
            >
              Explore Demo Workspace
            </Link>
          </div>
          <div className="mt-6 flex flex-wrap items-center gap-x-6 gap-y-2 text-xs text-slate-500">
            <span className="inline-flex items-center gap-1.5"><CheckCircle2 className="w-4 h-4 text-emerald-600" /> Strict tenant isolation</span>
            <span className="inline-flex items-center gap-1.5"><CheckCircle2 className="w-4 h-4 text-emerald-600" /> Configurable GST (CGST/SGST/IGST)</span>
            <span className="inline-flex items-center gap-1.5"><CheckCircle2 className="w-4 h-4 text-emerald-600" /> 14-day free trial</span>
          </div>
        </div>

        {/* Clean visual preview card */}
        <div className="rounded-2xl border border-slate-200 bg-slate-50 p-5 shadow-card">
          <div className="bg-white rounded-xl border border-slate-200 p-4 space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <p className="text-xs font-medium text-slate-500">Parbhani Home Services · Today (IST)</p>
                <p className="text-sm font-semibold text-slate-900">Dispatch & Operations Overview</p>
              </div>
              <span className="inline-flex items-center gap-1 text-[11px] font-medium bg-emerald-50 text-emerald-700 px-2 py-0.5 rounded-full ring-1 ring-emerald-200">
                <ShieldCheck className="w-3 h-3" /> Isolated Tenant
              </span>
            </div>
            <div className="grid grid-cols-3 gap-2.5">
              {[
                { label: 'Workflow', value: 'Booking → Job' },
                { label: 'Billing', value: 'GST PDF' },
                { label: 'Payments', value: 'UPI / Card' },
              ].map((s) => (
                <div key={s.label} className="rounded-lg bg-slate-50 border border-slate-100 p-3">
                  <div className="text-[11px] text-slate-500">{s.label}</div>
                  <div className="text-sm font-semibold text-slate-900 mt-0.5">{s.value}</div>
                </div>
              ))}
            </div>
            <div className="space-y-2 text-xs">
              {[
                { ref: 'JOB-PHS201', svc: 'AC Repair & Diagnostics', tag: 'Assigned · 10:00 IST', color: 'bg-blue-50 text-blue-700' },
                { ref: 'JOB-PHS202', svc: 'Split AC Installation', tag: 'Urgent · Unassigned', color: 'bg-amber-50 text-amber-700' },
                { ref: 'JOB-PHS203', svc: 'Plumbing Repair', tag: 'Completed · Paid', color: 'bg-emerald-50 text-emerald-700' },
              ].map((row) => (
                <div key={row.ref} className="flex items-center justify-between px-3 py-2 rounded-lg border border-slate-100">
                  <div>
                    <span className="font-semibold text-slate-800">{row.ref}</span>
                    <span className="text-slate-500 ml-2">{row.svc}</span>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[11px] font-medium ${row.color}`}>{row.tag}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* Industries */}
      <section className="border-y border-slate-100 bg-slate-50 py-10">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 text-center">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-5">
            Designed for service businesses across India
          </p>
          <div className="flex flex-wrap justify-center gap-2.5">
            {INDUSTRIES.map((ind) => (
              <span key={ind} className="inline-flex items-center gap-1.5 bg-white border border-slate-200 rounded-full px-3.5 py-1.5 text-xs font-medium text-slate-700">
                <Wrench className="w-3.5 h-3.5 text-brand-600" />
                {ind}
              </span>
            ))}
          </div>
        </div>
      </section>

      {/* Features */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-16 lg:py-20">
        <div className="max-w-2xl">
          <h2 className="text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">Everything required to run field operations</h2>
          <p className="mt-2 text-sm text-slate-600">From customer intake and dispatch to GST-compliant invoicing and verified reviews.</p>
        </div>
        <div className="mt-10 grid sm:grid-cols-2 lg:grid-cols-4 gap-5">
          {FEATURES.map((f) => {
            const Icon = f.icon;
            return (
              <div key={f.title} className="rounded-xl border border-slate-200/80 p-5 bg-white hover:border-brand-200 transition-colors">
                <div className="w-9 h-9 rounded-lg bg-brand-50 text-brand-600 flex items-center justify-center mb-3">
                  <Icon className="w-4 h-4" />
                </div>
                <h3 className="text-sm font-semibold text-slate-900">{f.title}</h3>
                <p className="mt-1.5 text-xs text-slate-600 leading-relaxed">{f.desc}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* Plans */}
      {plans && plans.length > 0 && (
        <section className="bg-slate-50 border-t border-slate-200/80 py-16">
          <div className="max-w-7xl mx-auto px-4 sm:px-6">
            <div className="text-center max-w-xl mx-auto mb-10">
              <h2 className="text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">Simple, transparent SaaS pricing</h2>
              <p className="mt-2 text-sm text-slate-600">Start free and scale your technicians, jobs, and integrations as your business grows.</p>
            </div>
            <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-5">
              {plans.map((p) => {
                let feats: string[] = [];
                try { feats = p.featuresJson ? JSON.parse(p.featuresJson) : []; } catch { feats = []; }
                const highlight = p.code === 'PROFESSIONAL';
                return (
                  <div
                    key={p.id}
                    className={`rounded-xl p-5 flex flex-col bg-white border ${
                      highlight ? 'border-brand-500 ring-1 ring-brand-500 shadow-sm' : 'border-slate-200'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <h3 className="text-base font-semibold text-slate-900">{p.name}</h3>
                      {highlight && <span className="text-[10px] font-semibold uppercase bg-brand-50 text-brand-700 px-2 py-0.5 rounded-full">Popular</span>}
                    </div>
                    <div className="mt-3 flex items-baseline gap-1">
                      <span className="text-2xl font-bold text-slate-900 tabular-nums">{formatINR(p.monthlyPriceInr)}</span>
                      <span className="text-xs text-slate-500">/month</span>
                    </div>
                    <p className="mt-2 text-xs text-slate-500">{p.description}</p>
                    <ul className="mt-4 space-y-2 text-xs text-slate-700 flex-1">
                      {feats.map((item) => (
                        <li key={item} className="flex items-start gap-2">
                          <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600 shrink-0 mt-0.5" />
                          <span>{item}</span>
                        </li>
                      ))}
                    </ul>
                    <Link
                      to={`/register?plan=${p.code}`}
                      className={`mt-5 text-center text-xs font-medium py-2 rounded-lg transition-colors ${
                        highlight ? 'bg-brand-600 text-white hover:bg-brand-700' : 'bg-slate-100 text-slate-800 hover:bg-slate-200'
                      }`}
                    >
                      Choose {p.name}
                    </Link>
                  </div>
                );
              })}
            </div>
          </div>
        </section>
      )}

      {/* Footer */}
      <footer className="border-t border-slate-200 py-8 px-4 sm:px-6 text-center text-xs text-slate-500">
        © {new Date().getFullYear()} TaskOrbit — Field Service Management & Operations Platform. Built for India (IST / INR / GST).
      </footer>
    </div>
  );
};
