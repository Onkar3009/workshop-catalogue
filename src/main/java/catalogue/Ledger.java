package catalogue;

import java.nio.file.*;
import java.sql.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.flywaydb.core.Flyway;
import java.time.Instant;

class Ledger {
    final JdbcTemplate db;
    Ledger(JdbcTemplate db) { this.db = db; }

    static void execute(String[] args) throws Exception {
        var source = new DriverManagerDataSource(System.getenv("SPRING_DATASOURCE_URL"),
                System.getenv("SPRING_DATASOURCE_USERNAME"), System.getenv("SPRING_DATASOURCE_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        var ledger = new Ledger(new JdbcTemplate(source));
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        switch (args[1]) {
            case "import" -> {
                String snapshot = Files.readString(Path.of(args[2]));
                transaction.executeWithoutResult(s -> ledger.insert(snapshot));
            }
            case "book" -> transaction.executeWithoutResult(s ->
                    System.out.println(ledger.book(args[2],Long.parseLong(args[3]),args[4])));
            case "cancel" -> transaction.executeWithoutResult(s -> ledger.cancel(args[2],Long.parseLong(args[3])));
            case "list" -> ledger.db.queryForList("select * from workshops order by id").forEach(System.out::println);
            default -> throw new IllegalArgumentException("Expected import, book, cancel or list");
        }
    }

    int insert(String snapshot) {
        var catalogue = new Catalogue();
        try { catalogue.load(snapshot); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid catalogue v1",e); }
        int added = 0;
        for (var w : catalogue.rows.values()) {
            var time = Timestamp.from(Instant.parse(w.startsAt()));
            int changed = db.update("insert into workshops(club,code,title,starts_at,capacity,remaining) values(?,?,?,?,?,?) on conflict do nothing",
                    w.clubCode(),w.workshopCode(),w.title(),time,w.capacity(),w.capacity());
            if (changed == 0 && !db.queryForObject("select exists(select 1 from workshops where club=? and code=? and title=? and starts_at=? and capacity=?)",
                    Boolean.class,w.clubCode(),w.workshopCode(),w.title(),time,w.capacity()))
                throw new Conflict("Definition changed");
            added += changed;
        }
        return added;
    }

    static class Conflict extends RuntimeException { Conflict(String message){super(message);} }
    record Result(long id, boolean replay) {}

    Result book(String student,long workshop,String key) {
        if (key.isBlank() || key.length()>128) throw new IllegalArgumentException("Invalid request key");
        // Serialize retries by actor even when different application instances handle them.
        db.queryForList("select pg_advisory_xact_lock(hashtext(?))",student);
        var existing = db.queryForList("select id,workshop from bookings where student=? and request_key=?",student,key);
        if (!existing.isEmpty()) {
            var row = existing.getFirst();
            if ((long)row.get("workshop") != workshop) throw new Conflict("Key reused");
            return new Result((long)row.get("id"),true);
        }
        if (db.update("update workshops set remaining=remaining-1 where id=? and remaining>0",workshop)==0)
            throw new Conflict("Unavailable");
        long id = db.queryForObject("insert into bookings(student,workshop,request_key) values(?,?,?) returning id",
                Long.class,student,workshop,key);
        db.update("insert into outbox(id) values(?)",id);
        return new Result(id,false);
    }

    boolean cancel(String student,long id) {
        var rows = db.queryForList("select workshop,active from bookings where student=? and id=? for update",student,id);
        if (rows.isEmpty()) return false;
        if ((boolean)rows.getFirst().get("active")) {
            db.update("update bookings set active=false where id=?",id);
            db.update("update workshops set remaining=remaining+1 where id=?",rows.getFirst().get("workshop"));
        }
        return true;
    }
}
