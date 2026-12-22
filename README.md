# Campus workshops

[Interactive browser demo](https://onkar3009.github.io/workshop-catalogue/) · [File-by-file manual](MANUAL.md) · [Verified benchmark](https://github.com/Onkar3009/workshop-catalogue/actions/runs/50984710055)

The public page uses browser storage. Run Compose below to use Spring and PostgreSQL.

A local Java 21 teaching application for a college fest. Follow one workshop from a club submission to a student receipt. The six exercises share a repository and one deployable Java process. PostgreSQL, Redis and RabbitMQ run in separate containers.

## Run on Windows

Use Docker Desktop with Linux containers. In PowerShell run each line in order. The first build downloads images and Maven dependencies. Save your generated password privately for subsequent starts. Replace the generation line with the previously saved value when reusing a volume.

```powershell
Set-Location 'D:\PROJECTS\PROJECT RELATED TO BACKEND JAVA\workshop-catalogue'
$env:DEMO_PASSWORD = [guid]::NewGuid().ToString()
docker compose up -d --build
docker compose logs --tail 30 app
$env:DEMO_PASSWORD
Start-Process 'http://localhost:8080/'
```

Sign in as organizer with the generated password. Open Organizer desk, choose fixtures/catalogue-v1.json, then Import. Sign out. Sign in as student, reserve a workshop, inspect My reservations, then cancel. Use peer for a second student. All accounts share one local demo password. The browser desk is served by Spring at / and reads real API responses. The earlier demo.html is a separate static CLI rehearsal.

If the app is starting, check /actuator/health and retry. If Docker reports a missing pipe, start the Linux engine first. A DNS failure during Maven download requires connectivity to Maven Central. Stop with docker compose down. The database volume survives container removal. Reuse the same password on subsequent starts with that volume.

## Learn the six exercises

### 1. Catalogue

Main.java dispatches commands. Catalogue.java parses each row with Jackson. A WorkshopKey record gives a HashMap both club and code for equality and hashing. Using code alone would collapse ART and ROBO. putIfAbsent keeps the first value. Compare the original with the normalized incoming record to decide duplicate versus conflict. OffsetDateTime requires an offset such as +05:30 or Z. Compare the resulting UTC instants. The map and records live on the heap. A method frame can hold local references to those objects. Explicit sorting avoids depending on HashMap iteration order.

```powershell
.\mvnw.cmd clean verify
java -jar target/workshop-catalogue.jar import fixtures/five-rows.json
java -jar target/workshop-catalogue.jar list
java -jar target/workshop-catalogue.jar report
java -jar target/workshop-catalogue.jar export catalogue-v1.json
```

Expect 2 accepted, 1 duplicate, 2 rejected on fresh state. ART has 12 seats and ROBO has 20. Restart and repeat the import. CatalogueTest checks stable output. The CLI assumes one writer and an atomic-rename filesystem. It keeps workshops.json in the current folder. The v1 handoff is UTF-8 JSON with schemaVersion 1 and sorted workshops. Review fixtures for the complete fields.

### 2. Ledger

Read V1__ledger.sql then Ledger.java. The unique club/code pair identifies the workshop. The partial unique index limits each student to one active seat. The update checks remaining > 0 while taking the database write lock. The booking and outgoing event join this transaction. A failed insert must roll all three changes back. Cancellation locks the booking before deciding whether to restore a seat.

```powershell
docker compose cp fixtures/catalogue-v1.json app:/tmp/catalogue.json
docker compose exec app java -jar /app.jar ledger import /tmp/catalogue.json
docker compose exec app java -jar /app.jar ledger list
```

The trusted terminal also accepts ledger book STUDENT WORKSHOP_ID KEY and ledger cancel STUDENT BOOKING_ID. Use disposable data for practice.

### 3. Discovery

In Portal.java trace GET /api/v1/workshops?clubCode=ART&page=0&size=20 to a parameterized query. The stable secondary sort by id resolves equal times. One SQL list query avoids a second query for each club. Try size=101 and explain the 400. The detail endpoint /api/v1/workshops/{id} reads live capacity.

### 4. Reservations

Spring Security creates a login session. The page retrieves a CSRF token from /session. The browser sends the token on writes and a stable request key on booking. The server takes the student name from the session. A key replay returns the original booking. A different student cannot cancel that booking. Follow smoke.py for exact requests and expected results.

### 5. Registration load

RaceTest starts 50 JDBC clients behind a barrier on a dedicated TEST_DB with the postgres account and DEMO_PASSWORD. The test checks one winner, one active booking and zero seats. The default build skips this test without TEST_DB. A JVM lock would protect only one process. PostgreSQL coordinates all writers. Redis caches only titles for two minutes. A cache miss falls back to SQL. Capacity is read separately on every detail request.

### 6. Confirmation delivery

Trace a booking ID through outbox, RabbitMQ confirmations, deliveries and receipts. Publishing waits for broker confirmation. The listener stores a delivery before returning. Duplicate IDs are harmless because the table has a primary key. Delivery sends an HTTP request to receiver.py in its own container. The receiver commits a unique SQLite row before responding. The Java sender records an acknowledgement in PostgreSQL. If the process dies after that insert, a retry sees the same ID. Inspect /ops/deliveries as organizer. POST /ops/replay/{id} with the CSRF token requeues a dead job.

## Scope

This is a local demo. The ledger uses Spring JDBC and Flyway. Sessions are in memory. The private receiver keeps its own SQLite volume. A single scheduler owns delivery work. No external email, distributed rate limiter, or production deployment is assumed. A successful test measures only its specified workload. The load test exercises the ledger directly. CI runs smoke.py against a fresh Compose database. Use a fresh test stack for that script because it assumes empty data. It intentionally drops a reply and restarts the application. Running it ends active sessions.

## Explore the API and reproduce the experiments

Open http://localhost:8080/swagger-ui/index.html for OpenAPI. The organizer uploads the exported fixture, students browse and reserve, and the worker contacts the private receiver over the Compose network. For a guided explanation read STUDY.md.

Run python benchmark.py warm on a seeded stack. Set $env:BYPASS_CACHE='true', run docker compose up -d --no-deps --force-recreate app, wait for health, then run python benchmark.py direct. Restore the flag to false and recreate app. Run this on disposable data. Each mode warms up 20 times and captures 200 sequential reads. See GitHub Actions artifacts for raw timings.

## Independent exercises

2. [seat-inventory-ledger](https://github.com/Onkar3009/seat-inventory-ledger)
3. [workshop-discovery-api](https://github.com/Onkar3009/workshop-discovery-api)
4. [student-reservation-portal](https://github.com/Onkar3009/student-reservation-portal)
5. [registration-load-lab](https://github.com/Onkar3009/registration-load-lab)
6. [booking-confirmation-delivery](https://github.com/Onkar3009/booking-confirmation-delivery)
