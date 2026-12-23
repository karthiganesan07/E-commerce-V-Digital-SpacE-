# V DigitaL SpacE — E-Commerce Microservices with Spring Boot

**V DigitaL SpacE** is an enterprise e-commerce platform built using Spring Boot microservices, React + Vite + Tailwind CSS, PostgreSQL, MongoDB, Apache Kafka, Razorpay Test Mode payments, and optional Gemini AI integration.

## Complete 7-Item Roadmap
 
| # | Priority | Item | Scope Summary | Status |
|---:|---|---|---|---|
| **1** | **P0** | **Refund Reconciliation** | Reconcile Orders `#405` & `#406`, verify Razorpay Test Mode refund status, prevent duplicate refunds & double stock restoration, idempotent reconciliation | **Current Execution** (`#405` reconciled; `#406` blocked externally by Razorpay Test Mode) |
| **2** | **P0** | **Security Hardening** | Gateway route lockdown, internal service auth (`X-Internal-Service-Token`), JWT/RBAC, rate limiting, CORS, Eureka/Actuator/Config hardening, secret protection | **Current Execution (Complete)** |
| **3** | **P1** | **Invoice & Billing Module** | GST & PDF invoice generation, Credit Notes for refunds, customer history/download, admin access, DB migrations & tests | **Complete** |
| **4** | **P1** | **Refund Email + Webhooks** | Refund HTML email templates & customer email resolution, deduplicated notifications, fail-closed Razorpay webhook signature verification, idempotent & out-of-order-safe event processing, docs & tests | **Complete** |
| **5** | **P1** | **Testing** | Full payment/refund Postman suite, browser E2E workflows, invoice/credit-note & admin workflows, full regression suite & report | Planned — Not Implemented |
| **6** | **P2** | **Catalog & Cart** | Server-side product pagination, DB-backed persistent cart, session sync, checkout/stock validation & query optimization | Planned — Not Implemented |
| **7** | **P3** | **Docker & Deployment** | Dockerfiles, Docker Compose env wiring, HTTPS, Redis where justified, health checks, deployment readiness & docs | Planned — Not Implemented |

> Roadmap items **1–4** are implemented. Items **5–7** remain planned and unimplemented.

> **Local Windows-First Scripts:** Run from workspace root using `scripts\setup-env.ps1`, `scripts\build-all.ps1`, `scripts\start-all.ps1 -WithFrontend`, `scripts\status.ps1`, `scripts\backup-db.ps1`, and `scripts\stop-all.ps1`. See `docs/BACKUP-AND-RECOVERY.md` for recovery procedures.

## Architecture Overview

This project implements a microservices architecture with the following components:

![micro-services-global-architecture.drawio](./diagrams/micro-services-global-architecture.drawio.png)																																																																																																																																																																																																																																					

### Infrastructure Services
- **Config Server** - Centralized configuration management
- **Discovery Service** - Service registry using Eureka
- **Gateway Service** - API Gateway for routing and load balancing

### Business Services
- **Customer Service** - Customer management and profiles
- **Product Service** - Product catalog and inventory management
- **Order Service** - Order processing and management
- **Payment Service** - Payment processing and transactions
- **Notification Service** - Email notifications for orders and payments

### Supporting Infrastructure
- **PostgreSQL** - Database for transactional data
- **MongoDB** - Database for notifications and customer data
- **Apache Kafka** - Event streaming for microservices communication
- **Zipkin** - Distributed tracing
- **MailDev** - Email testing in development

## Technology Stack

- **Java 17+**
- **Spring Boot 3.x**
- **Spring Cloud**
- **Spring Data JPA**
- **Spring Data MongoDB**
- **Apache Kafka**
- **PostgreSQL**
- **MongoDB**
- **Docker & Docker Compose**
- **Maven**

## Getting Started

### Prerequisites
- Java 17 or higher
- Maven 3.6+
- Docker and Docker Compose
- kubectl (for Kubernetes deployment)

### Running the Application

#### Option 1: Using Docker Compose (Recommended)

1. **Start Infrastructure Only**
   ```bash
   docker-compose -f docker-compose.infra.yml up -d
   ```

2. **Start Services Only** (after infrastructure is running)
   ```bash
   docker-compose -f docker-compose.services.yml up -d
   ```

3. **Start Everything Together**
   ```bash
   docker-compose -f docker-compose.infra.yml -f docker-compose.services.yml up -d
   # OR using the combined file
   docker-compose up -d
   ```

#### Option 2: Mixed (Infrastructure in Docker, Services Locally)

1. **Start Infrastructure Services**
   ```bash
   docker-compose -f docker-compose.infra.yml up -d
   ```

2. **Start Services Locally in Order**
   ```bash
   # 1. Config Server
   cd config-server && mvn spring-boot:run
   
   # 2. Discovery Service
   cd discovery && mvn spring-boot:run
   
   # 3. Gateway Service
   cd gateway && mvn spring-boot:run
   
   # 4. Business Services (can be started in parallel)
   cd customer && mvn spring-boot:run
   cd product && mvn spring-boot:run
   cd order && mvn spring-boot:run
   cd payment && mvn spring-boot:run
   cd notification && mvn spring-boot:run
   ```

#### Option 3: Using Kubernetes (Local Cluster)

1. **Setup Local Kubernetes Cluster**
   ```bash
   # Use the provided k8s setup script
   cd deployment
   ./k8s-setup.sh install    # Install prerequisites (kubectl, minikube, helm)
   ./k8s-setup.sh start      # Start local cluster
   ```

2. **Build and Deploy Services**
   ```bash
   # Build Docker images
   ./build-images.sh
   
   # Deploy to Kubernetes
   ./deploy-k8s.sh
   ```

3. **Access Services via Port Forwarding**
   ```bash
   # Gateway (main entry point)
   kubectl port-forward -n microservices svc/gateway 8080:8080
   
   # Eureka Dashboard
   kubectl port-forward -n microservices svc/discovery 8761:8761
   ```

4. **Monitor Deployment**
   ```bash
   ./k8s-setup.sh status     # Check cluster status
   kubectl get pods -n microservices  # Check pod status
   ```

### K8s Management Commands

The `k8s-setup.sh` script provides comprehensive cluster management:

```bash
# Cluster operations
./k8s-setup.sh start          # Start cluster
./k8s-setup.sh stop           # Stop cluster
./k8s-setup.sh restart        # Restart cluster
./k8s-setup.sh status         # Show status

# Application deployment
./k8s-setup.sh deploy k8s/    # Deploy from YAML files
./k8s-setup.sh get-all        # Show all resources

# Debugging
./k8s-setup.sh logs <pod-name>           # Get pod logs
./k8s-setup.sh exec <pod-name>           # Execute in pod
./k8s-setup.sh port-forward <svc> <port> # Port forward service
```

### Service Ports

| Service | Port |
|---------|------|
| Config Server | 8888 |
| Discovery Service | 8761 |
| Gateway Service | 8080 |
| Customer Service | 8090 |
| Product Service | 8050 |
| Order Service | 8070 |
| Payment Service | 8060 |
| Notification Service | 8040 |

### Infrastructure Ports

| Service | Port |
|---------|------|
| PostgreSQL | 5432 |
| PgAdmin | 5050 |
| MongoDB | 27017 |
| Mongo Express | 8081 |
| Kafka | 9092 |
| Zipkin | 9411 |
| MailDev | 1080 (Web), 1025 (SMTP) |

## API Documentation

The services expose RESTful APIs accessible through the Gateway at `http://localhost:8080`

### Sample API Endpoints

- **Customers**: `GET/POST/PUT/DELETE /api/v1/customers`
- **Products**: `GET/POST/PUT/DELETE /api/v1/products`
- **Orders**: `GET/POST /api/v1/orders`
- **Payments**: `POST /api/v1/payments`

## Event-Driven Architecture

The system uses Apache Kafka for asynchronous communication:

- **Order Events** → Notification Service (order confirmations & order status updates)
- **Payment & Refund Events** → Notification Service (payment confirmations, failures, refund processing, refund success & refund failure HTML emails with MongoDB deduplication)

## Refund Emails & Razorpay Webhooks (P1 Item 4)

### Required Environment Variables (`.env.local`)

Never commit real secrets or SMTP passwords to Git.

| Variable | Service | Default | Purpose |
|---|---|---|---|
| `RAZORPAY_WEBHOOK_SECRET` | `payment` | *(empty — fails closed)* | Dedicated HMAC-SHA256 webhook secret from Razorpay Dashboard (**never** reuses `RAZORPAY_KEY_SECRET`) |
| `MAIL_ENABLED` | `notification` | `false` | Enables SMTP delivery; keep `false` unless using local MailDev/Mailpit or valid production SMTP |
| `MAIL_HOST` | `notification` | `localhost` (local) / empty (`prod`) | SMTP server host (`localhost` for MailDev/Mailpit; required env var in `prod`) |
| `MAIL_PORT` | `notification` | `1025` (local) / `587` (`prod`) | SMTP port (`1025` for MailDev/Mailpit, `587` for STARTTLS) |
| `MAIL_USERNAME` | `notification` | *(empty)* | Required when `MAIL_SMTP_AUTH=true` |
| `MAIL_PASSWORD` | `notification` | *(empty)* | Required when `MAIL_SMTP_AUTH=true` |
| `MAIL_FROM` | `notification` | `no-reply@localhost` (local sink fallback) / **required in prod** | Verified sender address; external SMTP blocks `.local`/`.test`/`.invalid` sender or recipient domains |
| `MAIL_ALLOW_LOCAL_TEST_DOMAINS` | `notification` | `true` | Allows `.test`/`.local` recipients **only** when `MAIL_HOST` is a local trap (`localhost`, `maildev`, `mailpit`); external SMTP always blocks non-routable domains |
| `MAIL_SMTP_AUTH` | `notification` | `false` | Enable SMTP authentication (`true` in `prod`) |
| `MAIL_SMTP_STARTTLS` | `notification` | `false` | Enable STARTTLS (`true` in `prod`) |
| `CUSTOMER_SERVICE_URL` | `notification` | `http://localhost:8090/api/v1/customers` | Internal lookup to resolve the customer's registered email when webhook/refund events omit it |

### Supported Razorpay Webhook Events

Endpoint (via API Gateway): `POST /api/v1/payments/razorpay/webhook`
Required header: `X-Razorpay-Signature` (HMAC-SHA256 of raw request body signed with `RAZORPAY_WEBHOOK_SECRET`)
Optional header: `X-Razorpay-Event-Id` (persisted as `razorpay_webhook_event.event_key` for idempotency; falls back to SHA-256 of event metadata)

| Event | Behavior |
|---|---|
| `payment.captured` / `order.paid` | Validates exact amount & INR currency before claiming event ID; marks payment `SUCCEEDED` & confirms order; ignores if order already has a settled payment |
| `payment.failed` | Preserves failed attempt on `PENDING` payment row; never downgrades an already-paid order |
| `refund.created` | Transitions only `SUCCEEDED` / `REFUND_PENDING` → `REFUND_PROCESSING`; ignores late/out-of-order events after `REFUND_FAILED` or `REFUNDED` |
| `refund.processed` | Marks payment `REFUNDED`, restores inventory once via `order-service`, emits deduplicated `REFUNDED` in-app notification + HTML email |
| `refund.failed` | Marks payment `REFUND_FAILED` (never downgrades `REFUNDED`), records error safely, emits deduplicated `REFUND_FAILED` notification + HTML email |

### Razorpay Test Mode Webhook Setup

1. Expose your local API Gateway (`http://localhost:8080`) using an HTTPS tunnel (e.g., ngrok or Cloudflare Tunnel) when testing live deliveries from Razorpay.
2. In Razorpay Dashboard (**Test Mode** → **Settings → Webhooks → Add New Webhook**):
   - **Webhook URL:** `https://<your-tunnel-domain>/api/v1/payments/razorpay/webhook`
   - **Secret:** Generate a dedicated random webhook secret and store it as `RAZORPAY_WEBHOOK_SECRET` in `springboot-microservices/.env.local`.
   - **Active Events:** Select `payment.captured`, `order.paid`, `payment.failed`, `refund.created`, `refund.processed`, and `refund.failed`.
3. Restart `payment` so it picks up the new `RAZORPAY_WEBHOOK_SECRET`. If the secret is unset or invalid, the webhook endpoint fails closed with HTTP `401 Unauthorized`.

### Local Email & Webhook Testing

- **Local HTML Email Preview (MailDev or Mailpit):** Install/start **MailDev** (SMTP `1025`, Web UI `http://localhost:1080`) or **Mailpit** (SMTP `1025`, Web UI `http://localhost:8025`), set `MAIL_ENABLED=true`, `MAIL_HOST=localhost`, `MAIL_PORT=1025` in `.env.local` (or run `scripts\start-all.ps1 -WithFrontend -WithMailDev`), and restart `notification`. Leave `MAIL_ENABLED=false` when no local trap server is running so external relays never receive test addresses.
- **Recipient & Sender Validation Guardrails:** `EmailAddressValidator` validates email syntax before any SMTP send and **blocks non-routable/test domains** (`.test`, `.local`, `.localhost`, `.invalid`, `.internal`, `example.*`) whenever delivering via an external SMTP host (preventing `DNS NXDOMAIN` bounces such as `vdigitalspace.test`). Production deployments must configure `MAIL_HOST`, `MAIL_USERNAME`/`MAIL_PASSWORD` (when `MAIL_SMTP_AUTH=true`), and a verified domain `MAIL_FROM` via environment variables.
- **Local HMAC Webhook Check (PowerShell, Test Mode payload):**
  ```powershell
  $secret = "<your-local-webhook-secret>"
  $payload = '{"event":"refund.processed","created_at":1700000000,"payload":{"refund":{"entity":{"id":"rfnd_test_local","payment_id":"pay_test_local","amount":9999,"currency":"INR","status":"processed"}}}}'
  $hmac = [System.Security.Cryptography.HMACSHA256]::new([System.Text.Encoding]::UTF8.GetBytes($secret))
  $sig = ([System.BitConverter]::ToString($hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($payload)))).Replace('-','').ToLower()
  Invoke-WebRequest -Uri "http://localhost:8080/api/v1/payments/razorpay/webhook" -Method POST `
    -ContentType "application/json" -Headers @{ "X-Razorpay-Signature" = $sig; "X-Razorpay-Event-Id" = "evt_local_test_1" } -Body $payload
  ```
  Re-sending the same `X-Razorpay-Event-Id` returns `{"status":"duplicate_ignored",...}` with zero duplicate order updates, stock restorations, or emails.

## Development

### Project Structure
```
├── config-server/           # Centralized configuration server (Spring Cloud Config)
├── customer/                # Customer management microservice
├── discovery/               # Eureka service registry
├── gateway/                 # API Gateway for routing and security
├── notification/            # Notification microservice (email, etc.)
├── order/                   # Order processing microservice
├── payment/                 # Payment processing microservice
├── product/                 # Product catalog and inventory microservice
├── deployment/              # Deployment scripts, Docker Compose, Kubernetes YAMLs
│   ├── build-images.sh
│   ├── cleanup-k8s.sh
│   ├── deploy-k8s.sh
│   ├── docker-compose.infra.yml
│   ├── docker-compose.services.yml
│   ├── k8s-setup.sh
│   └── k8s/
│       ├── ingress.yaml
│       ├── namespace.yaml
│       ├── configmaps/
│       ├── deployments/
│       └── services/
├── diagrams/                # Architecture and service diagrams
│   └── micro-services.drawio
├── postman/                 # Postman collections and environment files
│   ├── E-commerce-Environment.postman_environment.json
│   ├── E-commerce-Microservices.postman_collection.json
│   └── QUICK_START_FLOWS.md
├── KUBERNETES.md            # Kubernetes deployment guide
├── README.md                # Project documentation
└── TODO.md                  # Roadmap and future enhancements
```

### Database Migrations

The Product service includes Flyway migrations in `product/src/main/resources/db/migration/`

## Monitoring and Observability

- **Service Discovery**: Eureka Dashboard at `http://localhost:8761`
- **Distributed Tracing**: Zipkin at `http://localhost:9411`
- **Database Management**: 
  - PgAdmin at `http://localhost:5050`
  - Mongo Express at `http://localhost:8081`
- **Email Testing**: MailDev at `http://localhost:1080`

## Documentation

- **[Kubernetes Deployment Guide](KUBERNETES.md)** - Complete guide for local K8s deployment
- **[API Testing Guide](postman/QUICK_START_FLOWS.md)** - Postman collection usage
- **[Docker Deployment](deployment/README-deployment.md)** - Docker Compose and K8s deployment
- **[Enhancement Roadmap](TODO.md)** - Future improvements and security enhancements

## Contributing

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Create a Pull Request

## License

This project is for educational purposes demonstrating Spring Boot microservices architecture.
