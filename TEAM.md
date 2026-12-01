# Team responsibilities

Replace `NAME1` through `NAME4` with the actual team members before the review. The names below are role placeholders, not Git author identities.

| Member | Responsibility | Owned folders | Rubric rows | Branches / workstreams |
|---|---|---|---|---|
| NAME1 | Gateway, Eureka, and shared security integration | `backend/api-gateway/`, `backend/eureka-server/`, gateway/security configuration | Microservices design & service discovery; Security | `feature/discovery-resilience`; gateway and Eureka parts of `feature/security` |
| NAME2 | Auth and course services | `backend/auth-service/`, `backend/course-service/` | REST API & HTTP methods; Security; Database & CRUD | `feature/rest-standardization`; auth/course parts of `feature/jpa-relationships` |
| NAME3 | Enrollment, payment, and notification services | `backend/enrollment-service/`, `backend/payment-service/`, `backend/notification-service/` | Microservices design & service discovery; REST API & HTTP methods; Security; Database & CRUD | `feature/security`; enrollment/payment/notification parts of `feature/jpa-relationships` |
| NAME4 | Frontend, documentation, and test coordination | `frontend/`, `docs/`, `scripts/`, `postman/`, `.github/` | Team coordination; evidence and verification across all rubric rows | `feature/jpa-relationships` frontend/tests; `docs/team-architecture` |

## Coordination rules

- Each owner reviews changes in their area and helps resolve integration issues across service boundaries.
- A workstream branch may touch another owner's files when required; notify that owner and request their review.
- Keep secrets, local databases, generated builds, and local environment files out of commits.
- Use pull requests and the review checklist in [CONTRIBUTING.md](CONTRIBUTING.md). Do not alter Git author identity to imply work by another person.
