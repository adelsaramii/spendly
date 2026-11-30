# ADR-004: Authentication: Spring Security + BCrypt + short-lived access JWT with refresh token rotation

> `adr_rnogqkgm` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
Spendly users sign in with email + password on two clients (Android, PWA) and expect sessions to persist across app restarts without re-entering credentials. The product carries personal financial data; sending user credentials to a third-party identity provider is a trust posture the design brief explicitly rejects ('warm wallet, not bank dashboard'). We need password storage, session establishment, session persistence across restarts, token refresh, and logout — all without a third-party vendor dependency and without rolling our own crypto.

## Decision
Use Spring Security as the authentication filter chain. Store password hashes with BCrypt (strength 12). Issue two tokens on login: a short-lived (15 min) access JWT signed with HS256 and a longer-lived (30 day) opaque refresh token stored in Postgres (`refresh_tokens` table, one-time-use, rotated on every refresh). Clients send `Authorization: Bearer <access-jwt>` on every API call. When the access token expires, clients POST the refresh token to `/api/v1/auth/refresh` and receive a new access + refresh pair (old refresh is marked used). Logout revokes the current refresh token row. No social login, no SSO in v1.

### Rationale
This is the standard Spring Security + JWT pattern documented in every Spring Boot tutorial from the last five years — well understood, auditable, no novel crypto. BCrypt with strength 12 is the modern baseline for password hashing (Argon2id would be marginally better but Spring's BCrypt is first-class). Short-lived access JWTs let us go fully stateless on reads (no DB hit per request to verify a session). Opaque refresh tokens in Postgres with rotation give us one-time-use semantics and server-side revocation (which stateless JWTs alone do not). Keycloak is a whole second Java service for a problem we do not have (SSO, SAML, social login). Auth0/Clerk solve the UX but at the cost of giving user accounts to a third party and a monthly bill that scales with MAU — wrong fit for the product posture.

## Alternatives considered
- ★ **Spring Security + BCrypt + Access JWT + Refresh Token Rotation**
  - Chosen. Stateless reads via access JWT; refresh via server-side rotating opaque token.
  - + Zero third-party dependency; user data stays on our Postgres
  - + Stateless access-token verification — no DB hit on the hot path
  - + Refresh token rotation detects token theft (used-twice = full revocation)
  - + Documented Spring Security pattern; large body of prior art
  - - We own password reset, email verification, rate limiting on /login — nothing hard, but it is code we write
  - - JWT revocation during the 15-minute access window is not possible without extra blocklist infra — accepted trade-off at 15min TTL
-   **Keycloak (self-hosted SSO)**
  - Standalone Keycloak service handling users, sessions, OIDC flows.
  - + Battle-tested; audit-friendly; social login / SAML / OIDC if we ever need them
  - + Admin UI for user management out of the box
  - - Runs a whole second JVM + its own Postgres — doubling infra cost and complexity for a single-sign-in flow
  - - Realm config is YAML / UI — version-controlling it is a known pain point
  - - Overkill for email+password only
-   **Auth0 / Clerk (hosted identity)**
  - Third-party SaaS owns users, login UI, sessions.
  - + Zero code to start; polished UI; social login included
  - + Security posture (MFA, breach detection) is maintained by a specialized vendor
  - - User accounts live at a third party — contradicts the 'personal wallet' trust posture
  - - Monthly cost scales with MAU; free tiers rug-pull historically
  - - Vendor lock-in — migrating identity off Auth0 later is painful
-   **Session cookies instead of JWT**
  - Classic HttpOnly session cookie, server-side session store (Postgres or Redis).
  - + Trivial revocation — delete the row
  - + No frontend token storage decisions (cookies are managed by the browser)
  - - Native Android has no cookie jar story that mirrors a browser's; CORS + credentials + cookie domain setups across PWA + Android get awkward
  - - Every API call hits the session store — not stateless

## Consequences
- Positive: Credentials never leave our infrastructure — matches the product trust posture
- Positive: Stateless verification keeps API hot-path fast and simple
- Positive: Refresh-rotation gives us detectable token theft and server-side revocation
- Positive: No recurring vendor bill
- Negative: We own password-reset email delivery (SMTP / SES / Postmark) — new dep to pick in Phase 5
- Negative: Access tokens valid for up to 15 minutes after logout; if that is unacceptable later, we add a short-lived in-memory JTI blocklist

## Trade-offs
Chose data sovereignty + operational simplicity over vendor polish. Auth0 would be faster to ship a login screen; we trade that for not handing financial-app user data to a third party and not paying MAU rent.

## Related catalog entries
- `backend-java-spring-boot`
- `db-postgresql`
