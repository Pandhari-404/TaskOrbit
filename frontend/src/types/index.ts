export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  timestamp: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface CompanySummary {
  id: string;
  name: string;
  slug: string;
  businessCategory: string;
  city: string;
  state: string;
  status: string;
  onboardingCompleted: boolean;
  gstin?: string | null;
}

export interface UserProfile {
  id: string;
  companyId?: string | null;
  fullName: string;
  email: string;
  phone?: string | null;
  status: string;
  emailVerified: boolean;
  roles: string[];
  company?: CompanySummary | null;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresInMs: number;
  user: UserProfile;
}

export interface Customer {
  id: string;
  fullName: string;
  phone: string;
  email?: string | null;
  gstin?: string | null;
  customerType: 'INDIVIDUAL' | 'BUSINESS';
  addressLine: string;
  landmark?: string | null;
  locality?: string | null;
  city: string;
  district?: string | null;
  state: string;
  pinCode: string;
  latitude?: number | null;
  longitude?: number | null;
  whatsappOptIn: boolean;
  notes?: string | null;
  active: boolean;
  createdAt: string;
}

export interface Technician {
  id: string;
  userId?: string | null;
  fullName: string;
  phone: string;
  email?: string | null;
  profileImageUrl?: string | null;
  experienceYears: number;
  workingArea?: string | null;
  pinCodesServed?: string | null;
  serviceCategoriesCsv?: string | null;
  skills: string[];
  availabilityStatus: string;
  workingStatus: string;
  locationTrackingConsent: boolean;
  lastLatitude?: number | null;
  lastLongitude?: number | null;
  lastLocationUpdatedAt?: string | null;
  ratingAvg: number;
  completedJobs: number;
  activeJobs: number;
  active: boolean;
  createdAt: string;
}

export interface ServiceCategory {
  id: string;
  name: string;
  description?: string | null;
  icon?: string | null;
  active: boolean;
  sortOrder: number;
}

export interface ServiceItem {
  id: string;
  categoryId?: string | null;
  categoryName?: string | null;
  name: string;
  code?: string | null;
  description?: string | null;
  basePriceInr: number;
  estimatedDurationMin: number;
  imageUrl?: string | null;
  sacHsnCode?: string | null;
  gstApplicable: boolean;
  gstRate: number;
  taxMode: 'TAX_EXCLUSIVE' | 'TAX_INCLUSIVE' | 'EXEMPT';
  available: boolean;
}

export interface Booking {
  id: string;
  bookingRef: string;
  customerId: string;
  customerName: string;
  customerPhone: string;
  serviceId: string;
  serviceName: string;
  scheduledDate: string;
  preferredTimeSlot: string;
  serviceAddress: string;
  city: string;
  state: string;
  pinCode: string;
  latitude?: number | null;
  longitude?: number | null;
  problemDescription?: string | null;
  estimatedAmount: number;
  status: string;
  rejectionReason?: string | null;
  source: string;
  attachmentFileIds: string[];
  createdAt: string;
}

export interface Job {
  id: string;
  jobCode: string;
  bookingId?: string | null;
  customerId: string;
  customerName: string;
  customerPhone: string;
  serviceId: string;
  serviceName: string;
  technicianId?: string | null;
  technicianName?: string | null;
  technicianPhone?: string | null;
  scheduledDate: string;
  scheduledTime: string;
  durationMinutes: number;
  priority: 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';
  serviceAddress: string;
  city: string;
  state: string;
  pinCode: string;
  latitude?: number | null;
  longitude?: number | null;
  problemDescription?: string | null;
  status: string;
  estimatedCost: number;
  finalCost?: number | null;
  completionSummary?: string | null;
  acceptedAt?: string | null;
  startedAt?: string | null;
  completedAt?: string | null;
  createdAt: string;
}

export interface JobDetail {
  job: Job;
  history: { id: string; fromStatus?: string | null; toStatus: string; changedByName?: string | null; note?: string | null; createdAt: string }[];
  notes: { id: string; authorName?: string | null; noteType: string; content: string; createdAt: string }[];
  attachments: { id: string; fileId: string; downloadUrl: string; stage: string; caption?: string | null; createdAt: string }[];
  materials: { id: string; itemId: string; itemName: string; quantity: number; unitPrice: number; totalPrice: number }[];
}

export interface InventoryItem {
  id: string;
  supplierId?: string | null;
  supplierName?: string | null;
  name: string;
  sku: string;
  category: string;
  unit: string;
  availableQuantity: number;
  minStockLevel: number;
  purchasePrice: number;
  sellingPrice: number;
  gstRate: number;
  lowStock: boolean;
  active: boolean;
}

export interface InvoiceItem {
  id: string;
  description: string;
  sacHsnCode?: string | null;
  quantity: number;
  unitPrice: number;
  discountAmount: number;
  taxMode: string;
  gstRate: number;
  taxableAmount: number;
  cgstRate: number;
  cgstAmount: number;
  sgstRate: number;
  sgstAmount: number;
  igstRate: number;
  igstAmount: number;
  lineTotal: number;
}

export interface Invoice {
  id: string;
  invoiceNumber: string;
  financialYear: string;
  documentType: string;
  jobId?: string | null;
  customerId: string;
  companyNameSnapshot: string;
  companyAddressSnapshot?: string | null;
  companyGstinSnapshot?: string | null;
  customerNameSnapshot: string;
  customerAddressSnapshot?: string | null;
  customerGstinSnapshot?: string | null;
  placeOfSupplyState?: string | null;
  interState: boolean;
  invoiceDate: string;
  dueDate: string;
  subtotalAmount: number;
  discountAmount: number;
  taxableAmount: number;
  cgstAmount: number;
  sgstAmount: number;
  igstAmount: number;
  totalTaxAmount: number;
  totalAmount: number;
  paidAmount: number;
  balanceAmount: number;
  status: string;
  einvoiceStatus: string;
  notes?: string | null;
  terms?: string | null;
  items: InvoiceItem[];
  createdAt: string;
}

export interface Payment {
  id: string;
  invoiceId: string;
  invoiceNumber: string;
  customerId: string;
  customerName: string;
  receiptNumber: string;
  amountInr: number;
  currency: string;
  paymentMethod: string;
  gatewayProvider: string;
  gatewayOrderId?: string | null;
  gatewayPaymentId?: string | null;
  status: string;
  referenceNote?: string | null;
  paidAt?: string | null;
  createdAt: string;
}

export interface DashboardOverview {
  totalCustomers: number;
  totalTechnicians: number;
  totalBookings: number;
  todaysJobs: number;
  pendingJobs: number;
  inProgressJobs: number;
  completedJobs: number;
  cancelledJobs: number;
  lowStockCount: number;
  totalRevenueInr: number;
  pendingPaymentsInr: number;
  monthlySeries: { month: string; revenue: number; bookings: number; completedJobs: number }[];
  categorySeries: { name: string; value: number }[];
  technicianPerformance: { name: string; completed: number; assigned: number; rating: number }[];
  paymentBreakdown: { name: string; value: number }[];
  recentBookings: { id: string; bookingRef: string; customerName: string; serviceName: string; scheduledDate: string; slot: string; status: string; amount: number }[];
  upcomingAppointments: { id: string; jobId?: string | null; title: string; technicianName: string; startTime: string; status: string }[];
  recentActivities: { id: string; status: string; actor?: string | null; note?: string | null; createdAt: string }[];
}

export interface NotificationItem {
  id: string;
  type: string;
  channel: string;
  title: string;
  message: string;
  entityType?: string | null;
  entityId?: string | null;
  readFlag: boolean;
  deliveryStatus: string;
  createdAt: string;
}

export interface PlanDto {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  monthlyPriceInr: number;
  yearlyPriceInr: number;
  maxTechnicians: number;
  maxMonthlyJobs: number;
  maxCustomers: number;
  maxUsers: number;
  mapsEnabled: boolean;
  inventoryEnabled: boolean;
  whatsappEnabled: boolean;
  analyticsEnabled: boolean;
  dispatchSmartEnabled: boolean;
  featuresJson?: string | null;
  active: boolean;
  sortOrder: number;
}
