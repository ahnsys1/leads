# Leads Platform – Rozšiřitelný Metadata-Driven CRM & Lead Systém

Plnohodnotný základ enterprise platformy pro vedení leadů a obchodních příležitostí postavený na principech **metadata-driven architektury** (databáze, formuláře, validace, workflow, reporty, RBAC oprávnění i verzování jsou uloženy a řízeny z PostgreSQL).

## Použité technologie
- **Backend:** Spring Boot **4.2.1**, Java **25**, Spring Security (stateless HMAC-SHA256 JWT), Spring Data JPA, JDBC, Flyway
- **Frontend:** Angular **22.3**, TypeScript **6**, standalone komponenty & Signals
- **Databáze:** PostgreSQL **17**

## Co systém obsahuje

### 1. Obchodní doména (CRM)
- `pipeline_stages` – číselník fází obchodního procesu s pravděpodobností
- `accounts` – firmy / společnosti
- `contacts` – kontaktní osoby s vazbou na firmy a souhlasem GDPR
- `leads` – poptávky, skóre, odhadovaná hodnota, další krok
- `opportunities` – obchodní příležitosti v Kanban pipeline
- `activities` – hovory, schůzky, e-maily, úkoly
- **Atomická konverze Lead → Firma + Kontakt + Příležitost** (včetně převodu aktivit a spuštění `ON_CONVERT` workflow)
- **Kanban Pipeline** – změna fáze automaticky vyhodnocuje `ON_STAGE_CHANGE` workflow

### 2. Metadata Engine & Web Designery
- **Schema Designer** (`/designers/schema`) – vytváření vlastních tabulek/entit, polí, vazeb (`meta_relations`) a validačních pravidel (`meta_validation_rules`). Nasazení provede bezpečný PostgreSQL DDL (`CREATE TABLE` / `ALTER TABLE` / indexy / FK) a uloží novou verzi.
- **Form / UI Designer** (`/designers/forms`) – skládání sekcí, sloupců a vazebních záložek ze zvolené tabulky. Dynamický runtime formulář (`/data/:entity/:id`) z metadat generuje pole, dropdowny z vazeb i klientskou validaci (stejná pravidla kontroluje i backend!).
- **Workflow Designer** (`/designers/workflows`) – pravidla `Trigger → Podmínky (AND) → Akce` (`SET_FIELD`, `CREATE_ACTIVITY`, `LOG_EVENT`) uložená v DB včetně logu spuštění (`workflow_executions`).
- **Report Designer** (`/designers/reports`) – definice vlastních reportů (`COUNT`, `SUM`, `AVG`, seskupení podle pole, typ grafu).

### 3. Verzování a nasazení metadat
- Každá změna entity, formuláře, workflow nebo reportu vytváří snapshot v tabulce `meta_versions` (`DRAFT` / `PUBLISHED` / `ARCHIVED`).
- U všech designerů je panel **Historie verzí** s prohlížením JSON snapshotu a tlačítkem **Aplikovat / Rollback** na libovolnou starší či novější verzi.
- **Verze a nasazení** (`/admin/deployments`) – export/import kompletního JSON balíčku metadat a historie nasazení (`meta_deployments`).

### 4. Rozšiřitelný RBAC
- V `/admin/rbac` lze vytvářet nové **role**, vlastní **moduly** i **uživatele**.
- Každé roli lze pro každý modul nastavit matici oprávnění: **`LIST` / `READ` / `CREATE` / `UPDATE` / `DELETE`**.
- Při vytvoření nové entity ve Schema Designeru se automaticky založí i její RBAC modul a zpřístupní administrátorovi.
- Postranní menu v Angular UI se dynamicky skládá podle oprávnění přihlášeného uživatele.

## Demo účty (vytváří se automaticky při startu)
| Username | Heslo | Role |
|---|---|---|
| `admin` | `admin123` | `ADMIN` (plný přístup včetně designerů a RBAC) |
| `manager` | `manager123` | `SALES_MANAGER` |
| `sales` | `sales123` | `SALES_REP` |
| `analyst` | `analyst123` | `ANALYST` (pouze čtení + reporty) |

## Spuštění

### Varianta A: Docker Compose (doporučeno)
```bash
cd /home/jan/Desktop/leads
docker compose up --build
```
- UI: http://localhost:4200
- Backend API: http://localhost:8080/api/health
- PostgreSQL: `localhost:5432` (`leads_db` / `leads` / `leads_secret`)

### Varianta B: Lokální vývoj
1. Spusťte PostgreSQL s databází `leads_db` (nebo `docker compose up -d postgres`).
2. Backend:
   ```bash
   cd /home/jan/Desktop/leads/backend
   mvn spring-boot:run
   ```
3. Frontend:
   ```bash
   cd /home/jan/Desktop/leads/frontend
   npm start
   ```

## Bezpečnost a škálovatelnost
- Stateless JWT autentizace (snadné horizontální škálování backendu za load balancerem).
- Veškeré dynamické SQL identifikátory (názvy tabulek, sloupců, indexů, FK) prochází striktní validací `[a-z][a-z0-9_]*` a hodnoty jsou předávány parametrizovaně.
- Serverové stránkování, indexy nad cizími klíči a stavy, HikariCP connection pool.
- Kompletní audit log (`app_audit_log`).
