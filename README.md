# TaskOrbit — Field Service Management & Operations Platform

> **"Manage Every Service. Track Every Task. Grow Your Business."**

TaskOrbit is an India-focused, multi-tenant Field Service Management (FSM) SaaS platform built with **React + Vite + TypeScript + Tailwind CSS**, **Java 21 + Spring Boot 3.4**, **PostgreSQL 16 + Flyway**, and **Docker Compose**.

It enables service businesses (AC/HVAC, plumbing, electrical, appliance repair, cleaning, pest control, solar, IT hardware repair) to register an isolated workspace and run end-to-end operations: bookings, smart technician dispatch, IST scheduling, mobile field execution with offline queueing, inventory tracking, configurable Indian GST invoicing with PDF generation, Razorpay/UPI payment verification, verified reviews, analytics, and SaaS subscription management.

---

## 1. Architecture & Documentation

See [ARCHITECTURE.md](./ARCHITECTURE.md) for the full architecture diagram, folder structure, multi-tenant isolation model, RBAC matrix, database schema, and compliance notes.

### Key Highlights
- **Strict Multi-Tenant Isolation**: Every tenant-owned record carries `company_id`. Tenant context is extracted solely from the verified JWT access token and enforced in every backend repository query and service check.
- **Role-Based Access Control (RBAC)**: `SUPER_ADMIN`, `COMPANY_OWNER`, `ADMIN`, `DISPATCHER`, `TECHNICIAN`, and `CUSTOMER`.
- **Indian Compliance Defaults**: `Asia/Kolkata` (IST) consistently, `INR` formatting, financial-year invoice sequences (`PHS/2026-27/0001`), configurable `CGST/SGST`, `IGST`, `TAX_INCLUSIVE`, `TAX_EXCLUSIVE`, and `EXEMPT` modes.
- **Privacy & Security**: JWT access + rotated SHA-256 refresh tokens, BCrypt (cost 12), auth rate limiting, audit logging, explicit consent flag before collecting/exposing technician GPS coordinates, safe file upload validation.

---

## 2. Technology Stack

| Layer | Technologies |
|-------|-------------|
| Frontend | React 18, Vite 6, TypeScript, Tailwind CSS, React Router 6, Axios, TanStack Query, Lucide React, Recharts, React Hook Form, Zod, Vitest |
| Backend | Java 21, Spring Boot 3.4.5, Spring Web, Spring Security, Spring Data JPA, Hibernate, STOMP WebSocket, JWT (`jjwt` 0.12.6), BCrypt, OpenPDF 2.0.3, SpringDoc OpenAPI |
| Database | PostgreSQL 16, Flyway Migrations (`V1`–`V3`), H2 (`local` / `test` profiles only) |
| Deployment | Docker, Docker Compose, Nginx reverse proxy, Spring Boot Actuator health checks |

---

## 3. Project Structure

```text
TaskOrbit/
├── backend/              # Java 21 + Spring Boot 3.4 REST & WebSocket API
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/taskorbit/
│       │   ├── config/        # Security, CORS, WebSocket, OpenAPI
│       │   ├── security/      # JWT, AuthPrincipal, TenantContext, RateLimitFilter
│       │   ├── common/        # ApiResponse, PageResponse, GlobalExceptionHandler, IstTime, MoneyUtil
│       │   ├── domain/        # Normalized JPA entities & tenant-scoped repositories
│       │   ├── modules/       # auth, platform, company, customer, technician, servicecatalog,
│       │   │                  # booking, job, dispatch, schedule, inventory, invoice, payment,
│       │   │                  # notification, report, review, subscription, support, audit, dashboard, storage
│       │   └── seed/          # Idempotent Indian demo data seeder
│       └── resources/
│           ├── application*.yml
│           └── db/migration/  # Flyway PostgreSQL migrations
├── frontend/             # React + Vite + TypeScript SaaS UI + Tech Mobile PWA + Customer Portal
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── public/manifest.webmanifest
│   └── src/
├── docker-compose.yml
├── .env.example
├── ARCHITECTURE.md
└── README.md
```

---

## 4. Environment Configuration

Copy `.env.example` to `.env` (never commit `.env`):

```bash
cp .env.example .env
```

Important integration flags:
- **PostgreSQL**: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- **JWT**: `JWT_SECRET` (use >= 32 random bytes Base64-encoded in production!)
- **Razorpay (Test Mode)**: Set `RAZORPAY_ENABLED=true`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`. When disabled, payments run in a clearly labeled local test simulation mode and still enforce server-side order verification & idempotency.
- **Google Maps Platform**: Set `VITE_GOOGLE_MAPS_API_KEY` (HTTP-referrer restricted). When unset, TaskOrbit shows a safe consent-gated coordinate list with direct Google Maps navigation links.
- **SMTP Email**: Set `MAIL_ENABLED=true` and SMTP credentials. Otherwise emails are logged cleanly in server logs during development.
- **WhatsApp Business Platform**: Set `WHATSAPP_ENABLED=true`, `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_ACCESS_TOKEN`. Respects customer opt-in and approved templates.
- **GST e-Invoicing**: Optional integration point (`EINVOICE_ENABLED`). Standard PDF invoices are explicitly noted as non-IRN invoices unless integrated with an authorized IRP/GSP.

---

## 5. Running the Application

### Option A: Docker Compose (Recommended Production-like Setup)
```bash
cp .env.example .env
docker compose up --build -d
```
- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8080/api`
- Swagger / OpenAPI UI: `http://localhost:8080/swagger-ui.html`
- Health Check: `http://localhost:8080/actuator/health`

### Option B: Local Development

**Backend (with PostgreSQL):**
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

**Backend (quick local run without PostgreSQL installed, using embedded H2 in PostgreSQL mode):**
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

**Frontend:**
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`. Vite proxies `/api` and `/ws` to `http://localhost:8080`.

---

## 6. Demo Accounts (`TASKORBIT_SEED_DEMO=true`)

Demo workspace: **Parbhani Home Services** (`parbhani-home-services`, Parbhani, Maharashtra, PIN `431401`)

| Role | Email | Password | Default Route |
|------|-------|----------|---------------|
| **Platform Super Admin** | `superadmin@taskorbit.in` | `Admin@1234` | `/platform` |
| **Company Owner** | `owner@parbhaniservices.in` | `Demo@1234` | `/dashboard` |
| **Admin** | `admin@parbhaniservices.in` | `Demo@1234` | `/dashboard` |
| **Dispatcher** | `dispatcher@parbhaniservices.in` | `Demo@1234` | `/dashboard` |
| **Technician** | `tech.amit@parbhaniservices.in` | `Demo@1234` | `/tech` |
| **Technician** | `tech.sagar@parbhaniservices.in` | `Demo@1234` | `/tech` |
| **Technician** | `tech.imran@parbhaniservices.in` | `Demo@1234` | `/tech` |
| **Customer** | `customer@parbhaniservices.in` | `Demo@1234` | `/portal` |

> **Security note:** Disable demo seeding (`TASKORBIT_SEED_DEMO=false`) and rotate all secrets before deploying to production.

---

## 7. API Groups

All protected endpoints require `Authorization: Bearer <accessToken>` and return a standard `ApiResponse<T>` envelope.

- `/api/auth` — Register company/customer, login, refresh, logout, forgot/reset password, email verify, profile
- `/api/platform` — Super Admin analytics, companies, plans, subscription payments, global settings
- `/api/companies`, `/api/settings`, `/api/users` — Workspace profile, GST/invoice/hours config, holidays, team CRUD
- `/api/customers` — Customer CRUD, search/filter, service/invoice/payment/review history
- `/api/technicians` — Technician CRUD, skills, availability, consent-gated GPS updates
- `/api/services` — Service categories & catalog with configurable GST rules
- `/api/bookings` — Bookings CRUD, reschedule, status workflow, convert to job
- `/api/jobs` — Job lifecycle, assignment w/ conflict check, status history, notes, photos, materials (auto inventory deduction)
- `/api/dispatch` — Dispatch board & smart technician ranking
- `/api/appointments` — IST calendar scheduling & overlap prevention
- `/api/inventory` — Items, low-stock alerts, suppliers, transactional stock adjustments & history
- `/api/invoices` — GST invoices (CGST/SGST/IGST), FY sequence, generate from job, PDF download, send
- `/api/payments` — Razorpay/UPI orders, server HMAC-SHA256 verify, webhook, idempotency, cash payments, refunds
- `/api/notifications` — In-app inbox, unread counts, templates, channel status
- `/api/reports` — Live analytics summary, CSV & PDF report exports
- `/api/reviews` — Verified reviews for completed jobs & moderation
- `/api/subscriptions` — Plans, current usage meters, backend limit enforcement, plan changes
- `/api/support` — Tickets, replies, statuses
- `/api/audit-logs` — Tenant/platform audit trail
- `/api/files` — Validated file uploads & tenant-scoped downloads

---

## 8. Running Tests

**Backend (JUnit 5 + Spring MockMvc + H2 test profile):**
```bash
cd backend
mvn test
```

**Frontend (TypeScript check + Vite production build + Vitest):**
```bash
cd frontend
npm run build
npm test
```

---

## 9. Production Deployment Checklist

1. Set `SPRING_PROFILES_ACTIVE=prod` and `TASKORBIT_SEED_DEMO=false`.
2. Supply a cryptographically random 64-byte Base64 `JWT_SECRET`.
3. Configure managed PostgreSQL backups and TLS termination in front of Nginx/backend.
4. Restrict `CORS_ALLOWED_ORIGINS` to your production domain(s).
5. Enable HTTP-referrer restrictions on `VITE_GOOGLE_MAPS_API_KEY`.
6. Configure Razorpay live keys, webhook URL (`/api/payments/webhooks/razorpay`), and webhook secret only after KYC approval.
7. Never commit `.env`, API keys, or uploaded customer files.
