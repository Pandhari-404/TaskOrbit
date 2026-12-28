import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  MapPin, Phone, WifiOff, RefreshCw, LogOut, Orbit, Camera, CheckCircle2,
  Navigation, Wrench, Clock,
} from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { InventoryItem, Job, JobDetail } from '../../types';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { useOfflineQueue } from '../../context/OfflineQueueContext';
import { formatDateIST, formatINR } from '../../lib/format';
import { Button, Card, Field, inputClass, LoadingState, Modal, StatusBadge } from '../../components/ui';

const NEXT_STEPS: Record<string, { label: string; next: string }[]> = {
  ASSIGNED: [{ label: 'Accept Job', next: 'ACCEPTED' }, { label: 'Reject', next: 'REJECTED' }],
  ACCEPTED: [{ label: 'Start Travelling', next: 'TRAVELLING' }],
  TRAVELLING: [{ label: 'Mark Arrived', next: 'ARRIVED' }],
  ARRIVED: [{ label: 'Start Service', next: 'IN_PROGRESS' }],
  IN_PROGRESS: [{ label: 'Complete Service', next: 'COMPLETED' }],
};

export const TechDashboardPage: React.FC = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const qc = useQueryClient();
  const { online, pendingCount, enqueueOrExecute, flushQueue } = useOfflineQueue();
  const [activeTab, setActiveTab] = useState<'today' | 'upcoming' | 'done'>('today');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [note, setNote] = useState('');
  const [matId, setMatId] = useState('');
  const [matQty, setMatQty] = useState('1');
  const [uploading, setUploading] = useState(false);

  const { data: jobs, isLoading } = useQuery({
    queryKey: ['my-tech-jobs'],
    queryFn: () => unwrap<Job[]>(api.get('/jobs/my')),
  });
  const { data: detail } = useQuery({
    queryKey: ['job-detail', selectedId],
    queryFn: () => unwrap<JobDetail>(api.get(`/jobs/${selectedId}`)),
    enabled: Boolean(selectedId),
  });
  const { data: invItems } = useQuery({
    queryKey: ['inventory-items'],
    queryFn: () => unwrap<InventoryItem[]>(api.get('/inventory/items')),
  });

  const advanceStatus = async (jobId: string, status: string) => {
    try {
      const done = await enqueueOrExecute({
        method: 'PATCH',
        url: `/jobs/${jobId}/status`,
        payload: { status, note: `Updated from technician mobile app` },
        description: `Set job ${status}`,
      });
      if (done) {
        qc.invalidateQueries({ queryKey: ['my-tech-jobs'] });
        qc.invalidateQueries({ queryKey: ['job-detail', selectedId] });
        toast.success(`Job marked ${status.replace('_', ' ')}.`);
      }
    } catch (err) {
      toast.error(getApiError(err));
    }
  };

  const addNoteMut = useMutation({
    mutationFn: () => enqueueOrExecute({
      method: 'POST',
      url: `/jobs/${selectedId}/notes`,
      payload: { noteType: 'WORK', content: note },
      description: 'Add work note',
    }),
    onSuccess: (done) => {
      setNote('');
      if (done) {
        qc.invalidateQueries({ queryKey: ['job-detail', selectedId] });
        toast.success('Work note saved.');
      }
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const addMatMut = useMutation({
    mutationFn: () => api.post(`/jobs/${selectedId}/materials`, { itemId: matId, quantity: Number(matQty) }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['job-detail', selectedId] });
      toast.success('Material recorded.');
      setMatId('');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const uploadPhoto = async (file: File, stage: 'BEFORE' | 'AFTER') => {
    if (!selectedId) return;
    setUploading(true);
    try {
      const fd = new FormData();
      fd.append('file', file);
      fd.append('category', `JOB_${stage}`);
      const uploaded = await unwrap<{ id: string }>(
        api.post('/files', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
      );
      await api.post(`/jobs/${selectedId}/attachments`, { fileId: uploaded.id, stage, caption: `${stage} photo` });
      qc.invalidateQueries({ queryKey: ['job-detail', selectedId] });
      toast.success(`${stage} photo uploaded.`);
    } catch (err) {
      toast.error(getApiError(err));
    } finally {
      setUploading(false);
    }
  };

  const todayStr = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
  const all = jobs ?? [];
  const filtered = all.filter((j) => {
    if (activeTab === 'done') return ['COMPLETED', 'CANCELLED', 'REJECTED'].includes(j.status);
    if (activeTab === 'upcoming') return j.scheduledDate > todayStr && !['COMPLETED', 'CANCELLED'].includes(j.status);
    return j.scheduledDate <= todayStr && !['COMPLETED', 'CANCELLED', 'REJECTED'].includes(j.status);
  });

  return (
    <div className="min-h-screen bg-slate-50 pb-20">
      <header className="sticky top-0 z-20 bg-white border-b border-slate-200 px-4 h-14 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <div className="w-8 h-8 rounded-lg bg-brand-600 text-white flex items-center justify-center"><Orbit className="w-4 h-4" /></div>
          <div className="leading-tight">
            <div className="text-sm font-bold text-slate-900">TaskOrbit Field</div>
            <div className="text-[11px] text-slate-500">{user?.fullName}</div>
          </div>
        </div>
        <button onClick={async () => { await logout(); navigate('/login'); }} className="text-xs text-slate-600 flex items-center gap-1 p-2">
          <LogOut className="w-4 h-4" />
        </button>
      </header>

      {(!online || pendingCount > 0) && (
        <div className="bg-amber-50 border-b border-amber-200 px-4 py-2 flex items-center justify-between text-xs text-amber-800">
          <span className="inline-flex items-center gap-1.5 font-medium">
            <WifiOff className="w-3.5 h-3.5" />
            {!online ? 'Offline mode — updates queued locally.' : `${pendingCount} update(s) ready to sync.`}
          </span>
          {online && pendingCount > 0 && (
            <button onClick={flushQueue} className="inline-flex items-center gap-1 font-semibold underline"><RefreshCw className="w-3 h-3" /> Sync</button>
          )}
        </div>
      )}

      <main className="max-w-lg mx-auto p-4 space-y-4">
        <div className="grid grid-cols-3 gap-2 bg-white border border-slate-200 rounded-xl p-1 text-xs font-medium">
          {[
            { id: 'today', label: 'Today', icon: Wrench },
            { id: 'upcoming', label: 'Upcoming', icon: Clock },
            { id: 'done', label: 'Completed', icon: CheckCircle2 },
          ].map((t) => (
            <button
              key={t.id}
              onClick={() => setActiveTab(t.id as 'today' | 'upcoming' | 'done')}
              className={`py-2 rounded-lg transition-colors ${activeTab === t.id ? 'bg-brand-600 text-white' : 'text-slate-600'}`}
            >
              {t.label}
            </button>
          ))}
        </div>

        {isLoading ? <LoadingState /> : filtered.length === 0 ? (
          <Card className="p-8 text-center text-xs text-slate-500">No jobs in this list right now.</Card>
        ) : (
          filtered.map((j) => (
            <Card key={j.id} className="p-4 space-y-3">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <div className="text-xs font-semibold text-brand-700">{j.jobCode} · {j.scheduledTime} IST</div>
                  <div className="text-sm font-semibold text-slate-900 mt-0.5">{j.serviceName}</div>
                  <div className="text-xs text-slate-600 mt-0.5">{j.customerName}</div>
                </div>
                <StatusBadge status={j.status} />
              </div>

              <div className="text-xs text-slate-500 flex items-start gap-1.5">
                <MapPin className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                <span>{j.serviceAddress}, {j.city} - {j.pinCode}</span>
              </div>

              <div className="flex flex-wrap gap-2">
                <a href={`tel:${j.customerPhone}`} className="inline-flex items-center gap-1 text-xs font-medium bg-slate-100 text-slate-700 px-3 py-1.5 rounded-lg">
                  <Phone className="w-3.5 h-3.5" /> Call
                </a>
                {j.latitude && j.longitude && (
                  <a href={`https://www.google.com/maps/dir/?api=1&destination=${j.latitude},${j.longitude}`} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-xs font-medium bg-blue-50 text-blue-700 px-3 py-1.5 rounded-lg">
                    <Navigation className="w-3.5 h-3.5" /> Navigate
                  </a>
                )}
                <Button size="sm" variant="secondary" onClick={() => setSelectedId(j.id)}>Open Workflow</Button>
              </div>

              {(NEXT_STEPS[j.status] ?? []).length > 0 && (
                <div className="flex gap-2 pt-2 border-t border-slate-100">
                  {NEXT_STEPS[j.status].map((step) => (
                    <Button
                      key={step.next}
                      size="sm"
                      variant={step.next === 'REJECTED' ? 'danger' : 'primary'}
                      className="flex-1"
                      onClick={() => advanceStatus(j.id, step.next)}
                    >
                      {step.label}
                    </Button>
                  ))}
                </div>
              )}
            </Card>
          ))
        )}
      </main>

      <Modal open={Boolean(selectedId)} onClose={() => setSelectedId(null)} title={detail ? detail.job.jobCode : 'Job Workflow'} size="md">
        {!detail ? <LoadingState /> : (
          <div className="space-y-4 text-xs">
            <div className="bg-slate-50 rounded-lg p-3 flex justify-between items-center">
              <div><div className="font-semibold text-slate-900">{detail.job.serviceName}</div><div className="text-slate-500">{formatDateIST(detail.job.scheduledDate)} · Est {formatINR(detail.job.estimatedCost)}</div></div>
              <StatusBadge status={detail.job.status} />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <label className="flex items-center justify-center gap-1.5 border border-dashed border-slate-300 rounded-lg py-2.5 cursor-pointer hover:bg-slate-50 font-medium text-slate-700">
                <Camera className="w-4 h-4 text-brand-600" /> {uploading ? 'Uploading...' : 'Before Photo'}
                <input type="file" accept="image/*" className="hidden" onChange={(e) => e.target.files?.[0] && uploadPhoto(e.target.files[0], 'BEFORE')} />
              </label>
              <label className="flex items-center justify-center gap-1.5 border border-dashed border-slate-300 rounded-lg py-2.5 cursor-pointer hover:bg-slate-50 font-medium text-slate-700">
                <Camera className="w-4 h-4 text-emerald-600" /> {uploading ? 'Uploading...' : 'After Photo'}
                <input type="file" accept="image/*" className="hidden" onChange={(e) => e.target.files?.[0] && uploadPhoto(e.target.files[0], 'AFTER')} />
              </label>
            </div>

            <Field label="Work Note">
              <div className="flex gap-2">
                <input value={note} onChange={(e) => setNote(e.target.value)} placeholder="Describe work done..." className={inputClass} />
                <Button size="sm" disabled={!note.trim()} onClick={() => addNoteMut.mutate()}>Add</Button>
              </div>
            </Field>

            <Field label="Add Material Used">
              <div className="flex gap-2">
                <select value={matId} onChange={(e) => setMatId(e.target.value)} className="flex-1 border rounded-lg px-2 py-1.5">
                  <option value="">Select material...</option>
                  {(invItems ?? []).map((it) => <option key={it.id} value={it.id}>{it.name} ({it.availableQuantity})</option>)}
                </select>
                <input type="number" step="0.5" min="0.5" value={matQty} onChange={(e) => setMatQty(e.target.value)} className="w-16 border rounded-lg px-2 py-1.5" />
                <Button size="sm" variant="secondary" disabled={!matId} onClick={() => addMatMut.mutate()}>Use</Button>
              </div>
            </Field>

            {detail.attachments.length > 0 && (
              <div>
                <p className="font-semibold text-slate-700 mb-1.5">Uploaded Photos ({detail.attachments.length})</p>
                <div className="flex flex-wrap gap-2">
                  {detail.attachments.map((a) => (
                    <span key={a.id} className="px-2 py-1 bg-slate-100 rounded text-[11px]">{a.stage} photo</span>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
};
