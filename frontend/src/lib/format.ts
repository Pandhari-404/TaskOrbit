export const INDIAN_STATES = [
  'Andhra Pradesh', 'Arunachal Pradesh', 'Assam', 'Bihar', 'Chhattisgarh', 'Delhi',
  'Goa', 'Gujarat', 'Haryana', 'Himachal Pradesh', 'Jharkhand', 'Karnataka',
  'Kerala', 'Madhya Pradesh', 'Maharashtra', 'Manipur', 'Meghalaya', 'Mizoram',
  'Nagaland', 'Odisha', 'Punjab', 'Rajasthan', 'Sikkim', 'Tamil Nadu',
  'Telangana', 'Tripura', 'Uttar Pradesh', 'Uttarakhand', 'West Bengal',
];

export const BUSINESS_CATEGORIES = [
  'AC & HVAC Services',
  'Plumbing Services',
  'Electrical Services',
  'Home Appliance Repair',
  'Cleaning & Maintenance',
  'Pest Control',
  'Solar Installation & Maintenance',
  'IT Hardware Repair',
  'Multi-Service Home Maintenance',
];

export function formatINR(value: number | string | null | undefined): string {
  const num = Number(value ?? 0);
  if (Number.isNaN(num)) return '₹0';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: num % 1 === 0 ? 0 : 2,
  }).format(num);
}

export function formatDateIST(value?: string | null): string {
  if (!value) return '—';
  const d = new Date(value.length === 10 ? `${value}T00:00:00+05:30` : value);
  if (Number.isNaN(d.getTime())) return value;
  return new Intl.DateTimeFormat('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    timeZone: 'Asia/Kolkata',
  }).format(d);
}

export function formatDateTimeIST(value?: string | null): string {
  if (!value) return '—';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return value;
  return (
    new Intl.DateTimeFormat('en-IN', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
      timeZone: 'Asia/Kolkata',
    }).format(d) + ' IST'
  );
}

export function statusColor(status?: string | null): string {
  const s = (status ?? '').toUpperCase();
  switch (s) {
    case 'COMPLETED':
    case 'PAID':
    case 'ACTIVE':
    case 'AVAILABLE':
    case 'PUBLISHED':
    case 'RESOLVED':
      return 'bg-emerald-50 text-emerald-700 ring-emerald-200';
    case 'IN_PROGRESS':
    case 'TRAVELLING':
    case 'ARRIVED':
    case 'ACCEPTED':
    case 'CONFIRMED':
    case 'ASSIGNED':
    case 'ISSUED':
    case 'TRIAL':
      return 'bg-blue-50 text-blue-700 ring-blue-200';
    case 'PENDING':
    case 'OPEN':
    case 'BUSY':
    case 'PARTIALLY_PAID':
    case 'WAITING_FOR_RESPONSE':
    case 'MEDIUM':
    case 'DRAFT':
      return 'bg-amber-50 text-amber-700 ring-amber-200';
    case 'CANCELLED':
    case 'REJECTED':
    case 'FAILED':
    case 'SUSPENDED':
    case 'OVERDUE':
    case 'URGENT':
    case 'HIGH':
    case 'REFUNDED':
      return 'bg-red-50 text-red-700 ring-red-200';
    default:
      return 'bg-slate-100 text-slate-700 ring-slate-200';
  }
}

export function humanizeStatus(status?: string | null): string {
  if (!status) return '—';
  return status
    .toLowerCase()
    .split('_')
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');
}

export function todayISO(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
}
