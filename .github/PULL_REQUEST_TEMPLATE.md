## Summary

<!-- Concise summary of the feature, refactor, or fix introduced by this PR. -->

## Architectural Impact (Hexagonal Layer)

- [ ] Domain (`domain.model`, `domain.event`, `domain.exception` — zero framework dependencies)
- [ ] Application (`application.port`, `application.service`)
- [ ] Infrastructure (`infrastructure.adapter`, persistence, messaging, web)
- [ ] CI/CD, Docker, or documentation

## Verification Checklist

- [ ] `mvn -B clean verify` passes all unit, WebMvc, and JPA tests
- [ ] Flyway migrations remain backwards-compatible and idempotent
- [ ] Docker image builds cleanly (`Dockerfile`)
