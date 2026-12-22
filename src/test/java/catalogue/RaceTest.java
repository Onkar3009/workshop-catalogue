package catalogue;

import java.util.concurrent.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.flywaydb.core.Flyway;
import static org.junit.jupiter.api.Assertions.*;

class RaceTest {
    @Test @EnabledIfEnvironmentVariable(named="TEST_DB", matches=".+")
    void failedSecondWriteRestoresInventory() {
        var source=new DriverManagerDataSource(System.getenv("TEST_DB"),"postgres",System.getenv("DEMO_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        var db=new JdbcTemplate(source);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(source));
        var ledger=new Ledger(db);
        long id=db.queryForObject("insert into workshops(club,code,title,starts_at,capacity,remaining) values('TEST',?,'Rollback',now(),2,2) returning id",Long.class,UUID.randomUUID().toString());
        String user=UUID.randomUUID().toString();
        tx.execute(s->ledger.book(user,id,"first"));
        assertThrows(org.springframework.dao.DuplicateKeyException.class,
                ()->tx.execute(s->ledger.book(user,id,"different")));
        assertEquals(1,db.queryForObject("select remaining from workshops where id=?",Integer.class,id));
    }

    @Test @EnabledIfEnvironmentVariable(named="TEST_DB", matches=".+")
    void oneWinner() throws Exception {
        var source=new DriverManagerDataSource(System.getenv("TEST_DB"),"postgres",System.getenv("DEMO_PASSWORD"));
        Flyway.configure().dataSource(source).load().migrate();
        var db=new JdbcTemplate(source);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(source));
        var ledger=new Ledger(db);
        long workshop=db.queryForObject("insert into workshops(club,code,title,starts_at,capacity,remaining) values('TEST',?,'Race',now(),1,1) returning id",Long.class,UUID.randomUUID().toString());
        var start=new CyclicBarrier(50);
        var results=new ArrayList<Future<Boolean>>();
        try(var pool=Executors.newFixedThreadPool(50)){
            for(int i=0;i<50;i++){
                String actor=UUID.randomUUID().toString();
                results.add(pool.submit(()->{
                    start.await(30,TimeUnit.SECONDS);
                    try {
                        tx.execute(s->ledger.book(actor,workshop,"first"));
                        return true;
                    } catch(Ledger.Conflict e){ return false; }
                }));
            }
            int winners=0;
            for(var result:results) if(result.get()) winners++;
            assertEquals(1,winners);
            assertEquals(0,db.queryForObject("select remaining from workshops where id=?",Integer.class,workshop));
            assertEquals(1,db.queryForObject("select count(*) from bookings where workshop=?",Integer.class,workshop));
        }
    }
}

