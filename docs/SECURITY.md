# AcademiaX security

## Authentication flow

1. The browser sends credentials to `POST /auth/login`. Registration and login, refresh, the public instructor directory, health probes, and Swagger documentation do not require a bearer token.
2. Auth-service signs access and refresh JWTs with the shared `JWT_SECRET`. Tokens include `iss`, `aud`, `exp`, `jti`, `sub`, and `token_type`. Access tokens expire after 15 minutes; refresh tokens are rotated and stored by hash.
3. The gateway validates access-token signature, issuer, audience, expiry, token ID, type, and identity claims. It removes client-supplied `X-User-*` headers before forwarding.
4. Course, enrollment, payment, and notification services independently validate the same bearer token and create a stateless Spring Security principal with `ROLE_STUDENT`, `ROLE_INSTRUCTOR`, or `ROLE_ADMIN`. The services also replace forwarded `X-User-*` values with values from the verified token.
5. Saga-only Feign calls include `X-Internal-Token`. The receiving service maps that credential to `ROLE_INTERNAL` only on its designated internal routes. Configure the same random value as `INTERNAL_TOKEN` for every backend service; never put it in frontend configuration or source control.
6. CORS is configured only at the gateway. It allows the configured web origins, including `PATCH`, and exposes `Location` for resource creation. The gateway adds browser security headers and forwards service `ApiError` responses.

Copy `.env.example` to `.env` and set strong, unique values for `JWT_SECRET` and `INTERNAL_TOKEN` before starting the stack. Both values must be at least 32 bytes. Keep `.env` private.

## Role-to-endpoint matrix

`Public` means no bearer token is needed. `Owner` means the authenticated account must own the referenced resource. All routes not listed as public require authentication; Swagger and health endpoints remain public.

| Service / endpoint | Public | STUDENT | INSTRUCTOR | ADMIN | INTERNAL |
|---|---:|---:|---:|---:|---:|
| Auth: `POST /auth/register`, `/auth/login`, `/auth/refresh` | Yes | — | — | — | — |
| Auth: `GET /auth/instructors` | Yes | — | — | — | — |
| Auth: `/auth/me`, `/auth/profile`, `/auth/sessions`, `/auth/logout*` | — | Self | Self | Self | — |
| Auth: `GET /auth/directory` | — | — | Yes | Yes | — |
| Auth: `/auth/users/**` | — | — | — | Yes | — |
| Course: `GET /courses/**` | Yes | — | — | — | — |
| Course: `POST /courses` | — | — | Yes | Yes | — |
| Course: `PUT/PATCH /courses/{id}` | — | — | Owner | Yes | — |
| Course: `DELETE /courses/{id}` | — | — | — | Yes | — |
| Course: `PUT /courses/{id}/reserve-seat`, `/release-seat` | — | — | — | — | Yes |
| Enrollment: `POST /enrollments` | — | Yes | — | Yes | — |
| Enrollment: `POST /enrollments/waitlist`, `GET /enrollments/my` | — | Yes | — | — | — |
| Enrollment: `GET /enrollments`, `/stats` | — | — | — | Yes | — |
| Enrollment: `GET /enrollments/course/{id}/roster` | — | — | Course owner | Yes | — |
| Enrollment: `GET /enrollments/student/{id}`, `/{id}`, `PUT/DELETE /{id}/cancel` | — | Owner | — | Yes | — |
| Enrollment: `PUT /enrollments/{id}/confirm`, `/fail`, `/refund`; `GET /enrollments/count` | — | — | — | — | Yes |
| Payment: `POST /payments`, `GET /payments/my` | — | Yes | — | — | — |
| Payment: `GET /payments`, `/stats` | — | — | — | Yes | — |
| Payment: `GET /payments/student/{id}`, `GET /payments/{id}`, `POST /payments/{id}/refund` | — | Owner | — | Yes | — |
| Payment: `POST /payments/{id}/confirm`, `/fail` | — | — | — | — | Yes |
| Notification: `POST /notifications` | — | — | — | — | Yes |
| Notification: `GET /notifications/my`, `/unread-count` | — | Yes | Yes | Yes | — |
| Notification: `GET /notifications/{id}`, read/update/delete routes | — | Owner | Owner | Owner | — |

Security failures use the standard JSON `ApiError` shape with HTTP `401` for missing or invalid credentials and `403` for authenticated callers without the required role or ownership.
