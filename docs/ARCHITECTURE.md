# Initial Architecture

```text
React + TypeScript (Vite)
          |
          | HTTP / JSON REST API
          v
Spring Boot REST API
          |
          +---- Spring Data JPA ---- PostgreSQL
          |
          +---- Object storage ----- MinIO
          |
          +---- PayHere Sandbox (later integration)
```

Start as a modular monolith in one Spring Boot application. Keep business domains separated by packages (identity, users, shops, catalogue, availability, bookings, payments, condition, relocation, disputes, reporting). Do not introduce microservices unless a clear requirement emerges.
