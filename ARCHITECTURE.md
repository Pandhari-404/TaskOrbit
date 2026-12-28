# TaskOrbit — Architecture, Database Schema & Implementation Plan

> **"Manage Every Service. Track Every Task. Grow Your Business."**
> India-focused, multi-tenant Field Service Management (FSM) SaaS Platform.

## 1. High-Level Architecture

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                          TaskOrbit Frontend                             │
│  React + Vite + TypeScript + Tailwind CSS + TanStack Query + Recharts   │
│  ┌──────────────┐ ┌──────────────────┐ ┌──────────────┐ ┌────────────┐ │
│  │ Company Admin│ │ Tech Mobile PWA  │ │ Customer     │ │ Platform   │ │
│  │ & Dispatcher │ │ (+Offline Queue) │ │ Portal       │ │ Super Admin│ │
│  └──────┬───────┘ └────────┬─────────┘ └──────┬───────┘ └─────┬──────┘ │
└─────────┼──────────────────┼──────────────────┼───────────────┼────────┘
          │ REST (Axios + JWT Refresh)  &  STOMP/WebSocket (SockJS)
          ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                     TaskOrbit Backend (Spring Boot 3.4)                 │
│  Java 21 • Spring Security • JWT • RBAC • Tenant Guard • Rate Limiting  │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ Modules: auth, platform, company, customer, technician,           │  │
│  │ servicecatalog, booking, job, dispatch, schedule, inventory,      │  │
│  │ invoice (GST + OpenPDF), payment (Razorpay/UPI), notification,    │  │
│  │ report (CSV/PDF), review, subscription, support, audit, dashboard,│  │
│  │ storage (secure local file store)                                 │  │
│  └───────────────────────────────────────────────────────────────────┘  │
└──────────────┬────────────────────────────────┬─────────────────────────┘
               │                                │
               ▼                                ▼
┌────────────────────────────┐   ┌────────────────────────────────────────┐
│ PostgreSQL 16 + Flyway     │   │ External Integration Adapters          │
│ (Strict company_id tenant  │   │ • Razorpay (Test Mode + HMAC Verify)   │
│  isolation + soft delete)  │   │ • Google Maps Platform (Config-gated)  │
│                            │   │ • WhatsApp Business API (Opt-in/Tmpl)  │
│                            │   │ • SMTP Email (Spring Mail)             │
│                            │   │ • GST e-Invoice Hook (Optional/Plugg.) │
└────────────────────────────┘   └────────────────────────────────────────┘
```

## 2. Folder Structure

```text
TaskOrbit/
├── backend/
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd / .mvn/
│   ├── Dockerfile
│   └── src/
│       ├── main/java/com/taskorbit/
│       │   ├── config/          # Security, WebSocket, CORS, OpenAPI, IST Jackson, Auditing
│       │   ├── security/        # JwtService, JwtAuthFilter, TenantContext, TenantGuard, RateLimitFilter
│       │   ├── common/          # ApiResponse, PageResponse, ApiException, GlobalExceptionHandler, Base entities, MoneyUtil
│       │   ├── modules/         # Vertical slice feature modules (entity, repository, dto, service, controller)
│       │   └── seed/            # DemoDataSeeder (Parbhani Home Services + Super Admin + Demo Isolation Tenant)
│       ├── main/resources/
│       │   ├── application*.yml
│       │   └── db/migration/    # V1__init_schema.sql, V2__seed_reference_data.sql, V3__indexes_and_constraints.sql
│       └── test/java/com/taskorbit/
├── frontend/
│   ├── package.json
│   ├── vite.config.ts
│   ├── Dockerfile / nginx.conf
│   ├── public/manifest.webmanifest
│   └── src/
│       ├── api/                 # Axios client + refresh queue + typed API modules
│       ├── types/               # Shared DTO types
│       ├── context/             # AuthContext, ToastContext, WebSocketContext, OfflineQueueContext
│       ├── components/          # ui/, layout/, shared/
│       ├── pages/               # public, onboarding, dashboard, bookings, jobs, schedule, dispatch, ...
│       └── test/                # Vitest + Testing Library tests
├── docker-compose.yml
├── .env.example
├── .gitignore
├── ARCHITECTURE.md
└── README.md
```

## 3. Multi-Tenant Isolation Model

- **Shared Database, Strict Discriminator (`company_id`)**: Every tenant-owned table has a non-null `company_id` foreign key referencing `companies(id)`.
- **Request-Scoped `TenantContext`**: Extracted exclusively from the verified JWT claim (never trusted from request headers or bodies).
- **Backend Enforcement**:
  - Every repository query filters explicitly by `companyId` (`findByIdAndCompanyId`, `findAllByCompanyId...`).
  - `TenantGuard` throws `403 Forbidden` / `404 Not Found` if a user attempts to access or mutate another company's entity.
  - Super Admin endpoints live under `/api/platform/**` and require `ROLE_SUPER_ADMIN`.
  - Customers can only access their own bookings, jobs, invoices, payments, and reviews.
  - Technicians can only mutate jobs assigned to them (unless also holding Admin/Owner/Dispatcher role).

## 4. Roles & Permissions

| Role | Scope | Capabilities |
|------|-------|--------------|
| `SUPER_ADMIN` | Platform | Companies lifecycle, plans, subscriptions, platform analytics, support tickets, settings |
| `COMPANY_OWNER` | Tenant | Full workspace access, team management, reports, financials, subscription, settings |
| `ADMIN` | Tenant | Customers, technicians, services, inventory, bookings, jobs, invoices, payments, reports |
| `DISPATCHER` | Tenant | Bookings, scheduling, job assignment, dispatch center, technician availability |
| `TECHNICIAN` | Tenant (Self) | Assigned jobs, accept/reject, status workflow, photos, notes, materials, completion, payment info |
| `CUSTOMER` | Tenant (Self) | Browse services, book, track, view invoices, pay online, submit verified reviews |

## 5. Core Database Tables (PostgreSQL + Flyway)

- **Platform & Auth**: `companies`, `company_settings`, `roles`, `permissions`, `role_permissions`, `users`, `user_roles`, `refresh_tokens`, `password_reset_tokens`, `email_verification_tokens`, `platform_settings`
- **Subscriptions**: `subscription_plans`, `subscriptions`, `subscription_payments`
- **CRM & Workforce**: `customers`, `technicians`, `technician_skills`, `technician_availability`, `technician_locations`
- **Catalog & Operations**: `service_categories`, `services`, `bookings`, `booking_attachments`, `jobs`, `job_assignments`, `job_status_history`, `job_notes`, `job_attachments`, `job_materials`, `appointments`, `company_holidays`
- **Inventory**: `suppliers`, `inventory_items`, `inventory_transactions`
- **Billing & Payments**: `invoice_sequences`, `invoices`, `invoice_items`, `payments`, `payment_transactions`
- **Engagement & Audit**: `notifications`, `notification_templates`, `reviews`, `support_tickets`, `support_replies`, `audit_logs`, `stored_files`

## 6. GST & Indian Compliance Rules

- **Timezone**: `Asia/Kolkata` (IST) consistently for scheduling, display, and invoice financial years (April 1 – March 31).
- **GST Calculation**: Configurable per service/item — supports `CGST + SGST` (intra-state), `IGST` (inter-state), `TAX_INCLUSIVE`, `TAX_EXCLUSIVE`, and `EXEMPT` / non-taxable. Zero hardcoded flat GST rate.
- **Invoice Numbering**: Unique atomic sequence per `(company_id, financial_year)` (e.g., `PHS/2026-27/0001`).
- **e-Invoicing**: Clean `EInvoiceProvider` interface ready for authorized GSP/IRP integration; PDF invoices explicitly labeled as tax invoices / bills of supply, never falsely claimed as government-registered IRNs.
- **DPDP & Privacy**: Explicit technician consent flag (`location_tracking_consent`) before recording or displaying live GPS coordinates; masked/role-scoped customer PII; audit trails on sensitive actions.
- **Razorpay Security**: Server-side order creation, HMAC-SHA256 signature verification, webhook signature check, idempotency keys, never trusts client success alone, never stores raw card data.

## 7. Phased Implementation Plan

1. **Phase 1**: Architecture, Flyway schema, Spring Boot scaffold, JWT/RBAC/multi-tenant security, auth & onboarding.
2. **Phase 2**: Company settings, team management, dashboard analytics, customers, technicians, service catalog.
3. **Phase 3**: Bookings, jobs, status history, conflict-checked scheduling (IST), dispatch center with smart assignment scoring.
4. **Phase 4**: Mobile-first technician PWA dashboard (offline action queue), photo uploads, real-time notifications + WebSocket.
5. **Phase 5**: Map panel (Google Maps config-gated + OpenStreetMap fallback preview), inventory with transactional stock deductions, GST invoices + OpenPDF, Razorpay test mode + cash payments.
6. **Phase 6**: WhatsApp Business / Email notification adapters, reports (CSV/PDF), verified reviews, SaaS subscriptions with backend limit enforcement, support tickets, Super Admin console.
7. **Phase 7**: Automated backend & frontend tests (auth, RBAC, tenant isolation, CRUD, workflows, GST math, payment verification, inventory transactions), Docker Compose, README documentation, full build verification.
