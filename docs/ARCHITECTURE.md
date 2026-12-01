# AcademiaX architecture

AcademiaX is a React application backed by seven Spring Boot services. The API Gateway is the browser-facing entry point, Eureka provides service discovery, and each data-owning service uses its own MySQL schema.

## Component diagram

```mermaid
flowchart LR
    subgraph Client["Client"]
        Browser["React frontend"]
    end
    subgraph Edge["Edge and discovery"]
        Gateway["Spring Cloud Gateway"]
        Eureka["Eureka registry"]
    end
    subgraph Services["Spring Boot services"]
        Auth["Auth service"]
        Course["Course service x2"]
        Enrollment["Enrollment service x2"]
        Payment["Payment service"]
        Notification["Notification service"]
    end
    subgraph Storage["Service-owned data"]
        AuthDb[("academiax_auth")]
        CourseDb[("academiax_course")]
        EnrollmentDb[("academiax_enrollment")]
        PaymentDb[("academiax_payment")]
        NotificationDb[("academiax_notification")]
    end

    Browser -->|"HTTPS or local HTTP API calls"| Gateway
    Gateway -.->|"service lookup"| Eureka
    Auth -.->|"registers"| Eureka
    Course -.->|"registers"| Eureka
    Enrollment -.->|"registers"| Eureka
    Payment -.->|"registers"| Eureka
    Notification -.->|"registers"| Eureka
    Gateway -->|"load-balanced routes"| Auth
    Gateway -->|"load-balanced routes"| Course
    Gateway -->|"load-balanced routes"| Enrollment
    Gateway -->|"load-balanced routes"| Payment
    Gateway -->|"load-balanced routes"| Notification
    Enrollment -->|"reserve or release seat"| Course
    Payment -->|"confirm or compensate enrollment"| Enrollment
    Enrollment -->|"send event notification"| Notification
    Auth --> AuthDb
    Course --> CourseDb
    Enrollment --> EnrollmentDb
    Payment --> PaymentDb
    Notification --> NotificationDb
```

## Enrollment and payment sequence

```mermaid
sequenceDiagram
    actor Student
    participant Gateway
    participant Enrollment
    participant Course
    participant Payment
    participant Notification

    Student->>Gateway: POST /enrollments
    Gateway->>Enrollment: Validate JWT and route request
    Enrollment->>Course: Read course and reserve seat
    Course-->>Enrollment: Seat reserved or conflict
    Enrollment->>Notification: Create seat-held notice
    Enrollment-->>Student: 201 SEAT_HELD with Location
    Student->>Gateway: POST /payments with idempotency key
    Gateway->>Payment: Validate JWT and route request
    Payment->>Enrollment: Verify enrollment and ownership
    Payment->>Payment: Authorize simulated payment
    Payment->>Enrollment: Confirm enrollment
    Enrollment->>Notification: Create payment-confirmed notice
    Payment-->>Student: 201 SUCCESS with Location
```

On a declined or failed payment, payment-service asks enrollment-service to fail the enrollment. Enrollment-service releases the held seat through course-service, records the state transition, and sends a failure notification. Internal saga calls carry `X-Internal-Token`; service-to-service business identifiers remain scalar IDs rather than cross-service JPA relationships.

## Service, port, and database ownership

| Component | Local port(s) | Data ownership |
|---|---:|---|
| React frontend | 5173 | Browser client; no database |
| API Gateway | 8080 | Routing, JWT verification, CORS, rate limiting; no database |
| Eureka server | 8761 | Service registry; no application database |
| auth-service | 8081 | `academiax_auth`: users and refresh tokens |
| course-service | 8082, 8092 | `academiax_course`: categories, courses, modules, lessons |
| enrollment-service | 8083, 8093 | `academiax_enrollment`: enrollments and status history |
| payment-service | 8084 | `academiax_payment`: payments, refunds, idempotency records |
| notification-service | 8085 | `academiax_notification`: notifications |
| MySQL | 3306 local; 3307 default Compose host port | Hosts the five independent service schemas |

The second course and enrollment instances share their respective service schema; they do not own separate databases. Docker Compose uses MySQL on its private network and exposes a configurable host port for local inspection.

## Service-local entity relationships

Relationships below are contained within each service schema. IDs such as `studentId`, `courseId`, `paymentId`, and notification `userId` are references across service boundaries and are intentionally not JPA relationships or cross-schema foreign keys.

### Auth service

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : "owns"
    USERS {
        bigint id PK
        varchar email UK
        varchar role
        boolean active
    }
    REFRESH_TOKENS {
        bigint id PK
        bigint user_id FK
        varchar token_hash
        varchar family_id
        boolean revoked
    }
```

### Course service

```mermaid
erDiagram
    CATEGORIES ||--o{ COURSES : "classifies"
    COURSES ||--o{ COURSE_MODULES : "contains"
    COURSE_MODULES ||--o{ LESSONS : "contains"
    CATEGORIES {
        bigint id PK
        varchar name UK
    }
    COURSES {
        bigint id PK
        bigint category_id FK
        varchar code UK
        bigint instructor_id
    }
    COURSE_MODULES {
        bigint id PK
        bigint course_id FK
        int position_index
    }
    LESSONS {
        bigint id PK
        bigint module_id FK
        int position_index
    }
```

### Enrollment service

```mermaid
erDiagram
    ENROLLMENTS ||--o{ ENROLLMENT_STATUS_HISTORY : "records"
    ENROLLMENTS {
        bigint id PK
        bigint student_id
        bigint course_id
        bigint payment_id
        varchar status
    }
    ENROLLMENT_STATUS_HISTORY {
        bigint id PK
        bigint enrollment_id FK
        varchar from_status
        varchar to_status
    }
```

### Payment service

```mermaid
erDiagram
    PAYMENTS ||--o{ REFUNDS : "has"
    PAYMENTS {
        bigint id PK
        bigint enrollment_id
        bigint student_id
        decimal amount
        varchar status
    }
    REFUNDS {
        bigint id PK
        bigint payment_id FK
        decimal amount
        varchar reason
        varchar refund_reference UK
    }
    IDEMPOTENCY_RECORDS {
        bigint id PK
        varchar idempotency_key UK
        varchar request_hash
    }
```

### Notification service

```mermaid
erDiagram
    NOTIFICATIONS {
        bigint id PK
        bigint user_id
        varchar type
        boolean read_status
    }
```

`NOTIFICATIONS.user_id` is the recipient's auth-service ID, not a local relationship. The notification schema is intentionally self-contained.

## Runtime and persistence patterns

- Spring Cloud Gateway routes requests using Eureka discovery and service load balancing. The browser does not call backend services directly.
- The gateway validates access JWTs; auth, course, enrollment, payment, and notification services also validate tokens and enforce endpoint roles and ownership.
- Feign clients support service-to-service requests, timeouts, retry/circuit-breaker behavior, and fallbacks. Saga-only endpoints require the internal token.
- Each service owns its schema and Flyway migrations. JPA reads use DTOs and fetch plans to avoid N+1 access; course seat allocation and payment operations protect their transactional invariants.
- The frontend is React with Vite. Payments are simulated; no real card charge or external payment processor is involved.
