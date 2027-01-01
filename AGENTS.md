---
applyTo: "backend/src/main/java/**/*.java"
---

# DDD architektura

- Každý modul rozděluj na vrstvy: `domain/`, `application/`, `infrastructure/`, `web/`.
- `domain/`: čisté entity, value objecty (`record`), doménové události a porty (rozhraní repozitářů a publisherů). Bez `JdbcTemplate`, `org.springframework.web.*` a bez `Map<String, Object>`.
- `application/`: aplikační služby závislé jen na portech z `domain/`. Bez SQL řetězců a bez webových typů (např. `MultipartFile` převáděj v `web/` na command record).
- `infrastructure/`: implementace repozitářů (JDBC/JPA), WebSocket/messaging adaptéry a SQL detaily.
- `web/`: REST controllery a mapování HTTP request/response na commandy a výsledky z `application/`.