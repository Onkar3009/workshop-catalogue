# Explain the workshop platform

## 1 · Trace a duplicate
Read fixtures/five-rows.json before Catalogue.java. Row two has the same normalized key and data. Row three changes capacity from 20 to 25. Row four reuses LAB-01 in another club. A record supplies equality and hashing across both codes. Hash collisions still require equality checks. Explain why replacing the map key with workshopCode would remove ART. Run CatalogueTest and locate the frozen export assertion.

## 2 · Break the second write
Open V1__ledger.sql and Ledger.book side by side. For capacity two, submit two different request keys from one student. The second decrement can succeed, then the unique active booking index rejects the insert. Transaction rollback must restore one seat. RaceTest.failedSecondWriteRestoresInventory asserts that exact state. The CLI uses a TransactionTemplate. HTTP calls enter a public @Transactional service boundary in Portal.

## 3 · Follow a read
Start at index.html refresh(), then Portal.browse. The inputs are query parameters, the database sees placeholders, and the response contains items and paging metadata. Change size to 101 and explain why the API rejects it. Inspect the schedule index and explain why sorting includes ID when two workshops start together. The list path uses SQL directly. Only the detail endpoint uses the title cache.

## 4 · Explain a retry
Read smoke.py and Portal.book. The session identifies the caller. The CSRF token accompanies writes. Ledger serializes retries with a transaction-scoped advisory lock and looks up the actor and request key. Same input returns the first ID. New input with that key conflicts. Cancellation checks the owner and locks the row before restoring capacity. Show why peer gets 404 and an owner retry gets 204.

## 5 · Interpret the experiment
Read RaceTest.oneWinner. A barrier releases 50 clients. Independent connections compete for a conditional UPDATE. Explain why a single remaining seat permits one winning transaction. This exercises JDBC, while benchmark.py measures end-to-end HTTP reads. A local network hop to Redis may cost more than the saved query. Quote the measured median and p95 with the sample count and hardware context.

## 6 · Recover from uncertainty
Read Delivery.publish, receive and deliver, then receiver.py. A committed outbox row survives a broker outage. A confirmation from RabbitMQ means the message reached the broker. The receiver can save a receipt and drop its response. The sender retries using the same ID. The SQLite primary key collapses duplicates. The sender stores the acknowledgement separately. Explain why duplicate network attempts remain possible.

## Panel demonstration
Import the two workshops, reserve a seat, refresh, sign out and inspect delivery history as organizer. Show the duplicate and rollback tests, then the lost-reply assertion in smoke.py. End with the limits of a single scheduler, a shared demo password and a single database server.
