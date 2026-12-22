# OpenLab | Follow one reservation through Java

Start at [the browser demo](https://onkar3009.github.io/workshop-catalogue/). Reserve the last Java seat, reload and cancel. That page uses local storage so each visitor has private sample data. To see the actual server, use the Compose instructions in README.md. Open two browser profiles and log in as student and peer. Their views share PostgreSQL.

## 1 · Start with the importer

* **src/main/java/catalogue/Main.java** is the entry point. A first argument of serve starts Spring. The ledger branch passes terminal arguments to Ledger. The remaining commands call run with two output streams. Keeping System.exit in main lets tests inspect failures safely.
* **fixtures/five-rows.json** is the input. Predict rows 1–5 as accept, duplicate, conflict, accept, invalid. The two accepted capacities sum to 32.
* **Catalogue.java** turns an array into a map. field validates a string before trimming it. merge uppercases the two codes, validates capacity, converts an offset timestamp to an instant, then calls putIfAbsent. A null previous value means a new key. Equal data increments duplicates. Other data under that key records a conflict. A HashMap can contain colliding hashes because equality resolves identity. WorkshopKey is immutable so its hash stays stable.
* **fixtures/catalogue-v1.json** freezes the output. json sorts by both codes before serialization. load checks the version and uses the same validation. save writes a temporary file in the destination directory and asks the filesystem for atomic replacement. Atomic rename protects readers from partial JSON. Multiple writers still need coordination.
* **MainTest.java** captures output and verifies help. **CatalogueTest.java** compares the whole snapshot, reloads it and submits malformed input. Try replacing the ART club with ROBO in a copy of the fixture. Predict why a second listing disappears.

## 2 · Persist a seat

* **src/main/resources/db/migration/V1__ledger.sql** creates workshops and bookings. Read the unique club/code constraint first. remaining tracks current supply. The partial unique index allows a student to rebook after a cancellation. outbox, deliveries and receipts describe successive stages of one confirmation. Flyway records applied migrations. Add a new version for a later change.
* **Ledger.java** owns SQL. execute builds a JDBC data source for terminal commands. insert validates the snapshot and preserves existing inventory on a matching reimport. book serializes requests per student for the transaction, checks the key, deducts capacity conditionally, inserts the booking, then saves the outgoing event. If a write fails, the outer transaction rolls back. cancel locks a matching owner row and increments capacity only on an active-to-cancelled transition.
* **RaceTest.java** deliberately triggers an active-booking uniqueness error after the second decrement. The test then checks the remaining count. Its second experiment places 50 independent JDBC clients at a barrier. A single successful reservation and a single active row are both required. These tests require TEST_DB and disposable PostgreSQL. Check skipped counts when reading logs.

## 3 · Read from Spring

* **Portal.java** receives JdbcTemplate and StringRedisTemplate via constructor injection. browse binds query parameters, limits page size, orders ties by ID and uses placeholders. Try GET /api/v1/workshops?clubCode=ART and then size=101. detail caches a title for two minutes and reads capacity live. If Redis is unavailable the code reads PostgreSQL. This is Spring JDBC. Although the build includes JPA dependencies, queries are explicit SQL.
* **src/main/resources/application.properties** enables publisher confirmations and returned-message detection, configures listener requeue behavior and bounds Redis waits. A slow dependency can otherwise delay every read.
* **src/main/resources/static/index.html** is served at /. start reads the session. refresh requests listings and the signed-in user's bookings. row uses textContent for server values. A UUID identifies one reservation attempt. The browser keeps the key during a retry and deletes it after success. The organizer imports a v1 file and inspects delivery state.
* **docs/index.html** runs the separate public sample with simulated local reservations. **demo.html** is the original offline command-line exercise.

## 4 · Protect the write

Read Portal.security, session, book and cancel in order. Session cookies identify the caller. A CSRF token accompanies write requests. The server uses Principal for ownership. A student cannot supply someone else's name in the body. Try the same key twice. HTTP 201 means creation, 200 replays the original ID, 409 signals a conflict. A repeated owner cancellation returns 204. A missing or foreign booking returns 404. The three demo accounts share one local password. Keep the stack bound to loopback.

* **smoke.py** drives real HTTP requests using separate cookie jars. It imports twice, verifies retry behavior and attempts a cancellation from a different student. It also restarts the app. Use an isolated empty stack.
* **browser_test.py** uses Playwright Chromium to drive the form, filter ART, reserve and cancel. A browser assertion catches broken page wiring even when API tests pass.

## 5 · Explain the measurements

**benchmark.py** fetches the same item 220 times, discards 20 warmups and writes 200 samples per mode. In [the reference run](https://github.com/Onkar3009/workshop-catalogue/actions/runs/50984710055), Redis gave 5.975 ms p95 versus 4.099 ms direct. One sequential client and two workshops favor cheap SQL. The extra Redis hop still leaves a live capacity query. This experiment cannot predict peak throughput. Explain the difference between a median, the 190th sorted observation of 200, and the last-seat concurrency assertion.

## 6 · Recover after a lost reply

* **Delivery.java** polls committed outbox rows. publish waits for broker confirmation and checks returned messages. receive stores one durable job per ID. deliver increments attempts, calls the private HTTP receiver and records success. Failures back off and every fourth unsuccessful attempt parks the job. An organizer can POST /ops/replay/{id} with a valid CSRF token to resume a dead job. One scheduler is assumed. A production multi-worker design needs a job claim or lease.
* **receiver.py** stores the ID as a SQLite primary key before returning 204. The smoke test creates a one-shot fault file. The receiver saves the first receipt and closes the connection. After restart and retry the unique key prevents duplicate visible receipts. The test checks attempts and database rows. This is a synthetic receiver, with no email provider.

## Build and operations files

* **pom.xml** pins Java, Spring Boot, plugins and dependencies. The executable JAR starts catalogue.Main. **mvnw.cmd**, **mvnw** and **.mvn/wrapper/maven-wrapper.properties** select the Windows or Unix launcher and Maven distribution. First use needs network access.
* **Dockerfile** builds with Maven and copies the packaged application into a Java runtime. **compose.yaml** connects app, db, redis, rabbit and receiver. The database and receiver volumes outlive a container restart. Keep the same database password across restarts.
* **.github/workflows/verify.yml** provisions a dedicated test database, runs Maven verification, boots the stack, probes health, invokes the tests and uploads the API schema, JAR and measurement files. **.gitignore** keeps generated output and local secrets outside commits.
* **README.md** is the setup reference. **STUDY.md** is the short viva rehearsal. This manual gives the reading order.

## Interview rehearsal

Show the two LAB-01 listings, the failed second write, the last-seat assertion and the lost response. For each, say which state must survive, which component enforces it and which test would fail if the rule disappeared. Finish by naming the demo limits and one change you would measure next.
