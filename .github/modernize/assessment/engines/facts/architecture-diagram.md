# Architecture Diagram

AcademiaX is a React frontend backed by Spring Boot microservices. Spring Cloud Gateway is the browser entry point, Eureka supports discovery, and each data-owning service has an independent MySQL schema.

## Application Architecture

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart TD
    subgraph Client["Client Layer"]
        Browser["React frontend"]
    end
    subgraph Edge["Gateway and Discovery"]
        Gateway["Spring Cloud Gateway"]
        Registry["Eureka registry"]
    end
    subgraph App["Spring Boot Services"]
        Auth["Auth service"]
        Course["Course service x2"]
        Enrollment["Enrollment service x2"]
        Payment["Payment service"]
        Notification["Notification service"]
    end
    subgraph Data["MySQL Data Layer"]
        AuthDb[("academiax_auth")]
        CourseDb[("academiax_course")]
        EnrollmentDb[("academiax_enrollment")]
        PaymentDb[("academiax_payment")]
        NotificationDb[("academiax_notification")]
    end

    Browser -->|"API requests"| Gateway
    Gateway -.->|"service lookup"| Registry
    Auth -.->|"registers"| Registry
    Course -.->|"registers"| Registry
    Enrollment -.->|"registers"| Registry
    Payment -.->|"registers"| Registry
    Notification -.->|"registers"| Registry
    Gateway -->|"routes requests"| Auth
    Gateway -->|"routes requests"| Course
    Gateway -->|"routes requests"| Enrollment
    Gateway -->|"routes requests"| Payment
    Gateway -->|"routes requests"| Notification
    Enrollment -->|"seat reservation"| Course
    Payment -->|"enrollment confirmation"| Enrollment
    Enrollment -->|"notification request"| Notification
    Auth -->|"JPA"| AuthDb
    Course -->|"JPA"| CourseDb
    Enrollment -->|"JPA"| EnrollmentDb
    Payment -->|"JPA"| PaymentDb
    Notification -->|"JPA"| NotificationDb
```

### Technology Stack Summary

| Layer | Technology | Version | Purpose |
|---|---|---|---|
| Backend runtime | Java | 17 target; CI uses JDK 21 | Service runtime and compilation target |
| Backend framework | Spring Boot | 3.3.5 | HTTP APIs, dependency injection, persistence |
| Service discovery | Spring Cloud Netflix Eureka | 2023.0.3 release train | Registration and discovery |
| Gateway and service calls | Spring Cloud Gateway and OpenFeign | 2023.0.3 release train | Routing and service-to-service HTTP |
| Persistence | Spring Data JPA, Hibernate, Flyway | Managed by Spring Boot; Flyway migrations | Relational persistence and schema evolution |
| Database | MySQL | 8.0 | Separate schema per data-owning service |
| Frontend | React, Vite | React 18.3; Vite 6.x | Browser UI and development/build tooling |
| Build and CI | Maven, npm, GitHub Actions | Maven 3.9+; Node 20 in CI | Backend verification and frontend production build |

### Data Storage & External Services

MySQL stores auth, course, enrollment, payment, and notification data in separate service-owned schemas. The two course instances share the course schema, and the two enrollment instances share the enrollment schema. Eureka is the service registry; the gateway and Feign clients use discovery and load balancing. Payment processing is simulated locally, with no external payment provider, message broker, or shared cache.

### Key Architectural Decisions

- The gateway is the only browser-facing API; backend services independently verify JWTs and enforce authorization.
- Cross-service references remain IDs. JPA relationships and foreign keys are limited to a service's own schema.
- Enrollment and payment use synchronous Feign calls for the seat-hold saga; compensation releases a held seat after payment failure.

## Component Relationships

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    subgraph cPresentation["Presentation"]
        cBrowser["React frontend"]
        cGateway["API Gateway"]
        cControllers["Service REST controllers"]
    end
    subgraph cBusiness["Business Logic"]
        cAuth["Auth service"]
        cCourse["Course service"]
        cEnrollment["Enrollment service"]
        cPayment["Payment service"]
        cNotification["Notification service"]
    end
    subgraph cData["Data Access"]
        cRepositories["Spring Data repositories"]
        cMySql[("MySQL schemas")]
    end
    subgraph cInfrastructure["Infrastructure"]
        cSecurity["JWT and role security"]
        cFeign["Feign clients and resilience"]
        cEureka["Eureka discovery"]
    end

    cBrowser -->|"HTTP API"| cGateway
    cGateway -->|"routes"| cControllers
    cControllers -->|"delegates"| cAuth
    cControllers -->|"delegates"| cCourse
    cControllers -->|"delegates"| cEnrollment
    cControllers -->|"delegates"| cPayment
    cControllers -->|"delegates"| cNotification
    cAuth -->|"queries"| cRepositories
    cCourse -->|"queries"| cRepositories
    cEnrollment -->|"queries"| cRepositories
    cPayment -->|"queries"| cRepositories
    cNotification -->|"queries"| cRepositories
    cRepositories -->|"SQL"| cMySql
    cEnrollment -->|"Feign seat calls"| cCourse
    cPayment -->|"Feign state calls"| cEnrollment
    cEnrollment -->|"Feign notice calls"| cNotification
    cSecurity -.->|"protects"| cGateway
    cSecurity -.->|"protects"| cControllers
    cFeign -.->|"resilience policies"| cEnrollment
    cEureka -.->|"service lookup"| cGateway
    cEureka -.->|"service lookup"| cFeign
```

### Component Inventory

| Component | Layer | Type | Responsibility |
|---|---|---|---|
| React frontend | Presentation | SPA | Catalogue, enrollment, payment, and administration screens |
| API Gateway | Presentation | Spring Cloud Gateway | Routes traffic, verifies JWTs, applies rate limiting and browser security policy |
| Service REST controllers | Presentation | Spring MVC controllers | Validate HTTP requests and expose service APIs |
| Auth service | Business Logic | Spring Boot service | Users, login, JWTs, refresh-token lifecycle |
| Course service | Business Logic | Spring Boot service | Course catalogue, categories, modules, lessons, atomic seat inventory |
| Enrollment service | Business Logic | Spring Boot service | Enrollment state machine, waitlist, status history, saga coordination |
| Payment service | Business Logic | Spring Boot service | Simulated payments, idempotency, refunds, enrollment confirmation |
| Notification service | Business Logic | Spring Boot service | Persisted user notifications and read state |
| Spring Data repositories | Data Access | JPA repositories | Service-local query, paging, relationship loading, and aggregation |
| MySQL schemas | Data Access | Relational database | Persistent data isolated by service ownership |
| JWT and role security | Infrastructure | Filters and security configuration | Token validation, roles, ownership, internal-call authentication |
| Feign clients and resilience | Infrastructure | HTTP clients | Service calls with timeouts, retry/circuit breaker, and typed fallbacks |
| Eureka discovery | Infrastructure | Registry server | Service registration and discovery |
