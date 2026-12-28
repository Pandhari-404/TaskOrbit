import React from 'react';
import { MapPin, ExternalLink, ShieldCheck } from 'lucide-react';

interface MapMarker {
  id: string;
  label: string;
  sublabel?: string;
  lat: number;
  lng: number;
  type: 'job' | 'technician' | 'customer';
}

export const MapPanel: React.FC<{ markers: MapMarker[]; title?: string }> = ({
  markers,
  title = 'Service Area & Locations',
}) => {
  const apiKey = import.meta.env.VITE_GOOGLE_MAPS_API_KEY as string | undefined;
  const first = markers[0];
  const centerLat = first?.lat ?? 19.2608;
  const centerLng = first?.lng ?? 76.7748;

  const googleNavUrl = (lat: number, lng: number) =>
    `https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}`;

  return (
    <div className="rounded-xl border border-slate-200 bg-white overflow-hidden">
      <div className="flex items-center justify-between px-4 py-3 border-b border-slate-100">
        <div className="flex items-center gap-2 text-sm font-medium text-slate-900">
          <MapPin className="w-4 h-4 text-brand-600" />
          <span>{title}</span>
        </div>
        <span className="inline-flex items-center gap-1 text-[11px] text-slate-500">
          <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
          {apiKey ? 'Google Maps connected' : 'Consent-gated location view'}
        </span>
      </div>

      {apiKey ? (
        <iframe
          title={title}
          className="w-full h-64 border-0"
          loading="lazy"
          referrerPolicy="no-referrer-when-downgrade"
          src={`https://www.google.com/maps/embed/v1/view?key=${encodeURIComponent(apiKey)}&center=${centerLat},${centerLng}&zoom=13`}
        />
      ) : (
        <div className="bg-slate-50 px-4 py-5 border-b border-slate-100 text-xs text-slate-600">
          <p className="font-medium text-slate-800">Google Maps Embed API key not configured</p>
          <p className="mt-1 text-slate-500">
            Set <code className="bg-slate-200/70 px-1 rounded">VITE_GOOGLE_MAPS_API_KEY</code> (HTTP-referrer restricted)
            to enable embedded interactive maps. Direct Google Maps navigation links below work immediately.
          </p>
        </div>
      )}

      <div className="divide-y divide-slate-100 max-h-60 overflow-y-auto">
        {markers.length === 0 ? (
          <p className="text-xs text-slate-400 px-4 py-6 text-center">No consented GPS coordinates available for this filter.</p>
        ) : (
          markers.map((m) => (
            <div key={m.id} className="flex items-center justify-between gap-3 px-4 py-2.5 text-xs">
              <div className="min-w-0">
                <div className="flex items-center gap-1.5">
                  <span
                    className={`w-2 h-2 rounded-full shrink-0 ${
                      m.type === 'technician' ? 'bg-emerald-500' : m.type === 'job' ? 'bg-brand-600' : 'bg-amber-500'
                    }`}
                  />
                  <span className="font-medium text-slate-800 truncate">{m.label}</span>
                  <span className="text-[10px] uppercase text-slate-400">{m.type}</span>
                </div>
                {m.sublabel && <p className="text-slate-500 truncate mt-0.5 pl-3.5">{m.sublabel}</p>}
              </div>
              <a
                href={googleNavUrl(m.lat, m.lng)}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 text-brand-600 hover:text-brand-700 font-medium shrink-0"
              >
                Directions
                <ExternalLink className="w-3 h-3" />
              </a>
            </div>
          ))
        )}
      </div>
    </div>
  );
};
