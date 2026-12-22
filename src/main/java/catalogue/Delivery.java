package catalogue;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.io.IOException;

@Component
@EnableScheduling
class Delivery {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final JdbcTemplate db;
    final RabbitTemplate broker;
    Delivery(JdbcTemplate db,RabbitTemplate broker) { this.db=db; this.broker=broker; }

    @Bean Queue confirmations() { return new Queue("confirmations",true); }

    @Scheduled(fixedDelay=1000)
    public void publish() throws Exception {
        for (var event:db.queryForList("select id from outbox where not published order by id limit 20")) {
            long id=(long)event.get("id");
            var confirm=new CorrelationData();
            broker.convertAndSend("","confirmations",Long.toString(id),confirm);
            if (confirm.getFuture().get(5,TimeUnit.SECONDS).isAck() && confirm.getReturned()==null)
                db.update("update outbox set published=true where id=?",id);
        }
    }

    @RabbitListener(queues="confirmations")
    public void receive(String message) {
        db.update("insert into deliveries(id) values(?) on conflict do nothing",Long.parseLong(message));
    }

    @Scheduled(fixedDelay=1000)
    public void deliver() throws InterruptedException {
        for (long id:db.queryForList("select id from deliveries where status='pending' and due<=now() limit 20",Long.class)) {
            db.update("update deliveries set attempts=attempts+1 where id=?",id);
            try {
                var request = HttpRequest.newBuilder(URI.create("http://receiver:9000/confirm/" + id))
                        .timeout(Duration.ofSeconds(3)).POST(HttpRequest.BodyPublishers.noBody()).build();
                var response = client.send(request, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() != 204) throw new IOException("Receiver refused delivery");
                db.update("insert into receipts(id) values(?) on conflict do nothing",id);
                db.update("update deliveries set status='delivered' where id=?",id);
            } catch (IOException | org.springframework.dao.DataAccessException e) {
                db.update("update deliveries set status=case when attempts%4=0 then 'dead' else 'pending' end,due=now()+interval '2 seconds'*(1+attempts%4) where id=?",id);
            }
        }
    }
}
