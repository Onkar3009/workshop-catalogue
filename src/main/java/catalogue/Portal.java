package catalogue;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.security.Principal;
import java.util.*;
import java.time.*;

@RestController
public class Portal {
    final Ledger ledger;
    final JdbcTemplate db;
    final StringRedisTemplate redis;
    Portal(JdbcTemplate db,StringRedisTemplate redis) {
        this.db=db;
        this.redis=redis;
        ledger=new Ledger(db);
    }

    @Bean
    InMemoryUserDetailsManager users() {
        var users = new InMemoryUserDetailsManager();
        String hash = "{bcrypt}" + new BCryptPasswordEncoder().encode(System.getenv("DEMO_PASSWORD"));
        for (String name : List.of("student","peer","organizer"))
            users.createUser(User.withUsername(name).password(hash).roles(name.equals("organizer")?"ADMIN":"STUDENT").build());
        return users;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET,"/","/index.html","/api/v1/workshops/**","/actuator/health","/v3/api-docs/**","/swagger-ui/**","/swagger-ui.html").permitAll()
                .requestMatchers("/ops/**","/api/v1/catalogue-imports").hasRole("ADMIN")
                .anyRequest().authenticated()).formLogin(form -> form.defaultSuccessUrl("/",true))
                .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor((req,res,ex)->res.setStatus(401),req->!req.getRequestURI().equals("/login"))).build();
    }

    @GetMapping("/session")
    Object session(Principal user,CsrfToken token) {
        return Map.of("user",user.getName(),"csrf",token.getToken());
    }

    @GetMapping("/api/v1/workshops")
    Object browse(@RequestParam(defaultValue="") String clubCode,
                  @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
                  @RequestParam(defaultValue="1970-01-01T00:00:00Z") Instant from) {
        if (page<0 || size<1 || size>100) throw new IllegalArgumentException("Invalid pagination");
        return Map.of("page",page,"size",size,"items",db.queryForList(
            "select * from workshops where (?='' or club=?) and starts_at>=? order by starts_at,id limit ? offset ?",
            clubCode,clubCode,java.sql.Timestamp.from(from),size,(long)page*size));
    }

    @GetMapping("/api/v1/workshops/{id}")
    ResponseEntity<?> detail(@PathVariable long id) {
        String key="workshop:title:"+id;
        if ("true".equals(System.getenv("BYPASS_CACHE"))) {
            var titles=db.queryForList("select title from workshops where id=?",String.class,id);
            if(titles.isEmpty()) return ResponseEntity.status(404).body(Map.of("code","WORKSHOP_NOT_FOUND"));
            return ResponseEntity.ok(Map.of("title",titles.getFirst(),"remaining",db.queryForObject(
                "select remaining from workshops where id=?",Integer.class,id)));
        }
        String title=null;
        try { title=redis.opsForValue().get(key); } catch (org.springframework.dao.DataAccessException ignored) {}
        if (title==null) {
            var titles=db.queryForList("select title from workshops where id=?",String.class,id);
            if(titles.isEmpty()) return ResponseEntity.status(404).body(Map.of("code","WORKSHOP_NOT_FOUND"));
            title=titles.getFirst();
            try { redis.opsForValue().set(key,title,Duration.ofMinutes(2)); }
            catch (org.springframework.dao.DataAccessException ignored) {}
        }
        return ResponseEntity.ok(Map.of("title",title,"remaining",db.queryForObject(
            "select remaining from workshops where id=?",Integer.class,id)));
    }

    @PostMapping("/api/v1/catalogue-imports") @Transactional
    public Object upload(@RequestBody String json) { return Map.of("added",ledger.insert(json)); }

    @PostMapping("/api/v1/workshops/{id}/bookings") @Transactional
    public ResponseEntity<?> book(@PathVariable long id,@RequestHeader("Idempotency-Key") String key,Principal user) {
        var result=ledger.book(user.getName(),id,key);
        return ResponseEntity.status(result.replay()?200:201).header("Location","/api/v1/bookings/"+result.id()).body(result);
    }

    @GetMapping("/api/v1/me/bookings")
    Object mine(Principal user) { return db.queryForList("select * from bookings where student=? order by id",user.getName()); }

    @DeleteMapping("/api/v1/bookings/{id}") @Transactional
    public ResponseEntity<Void> cancel(@PathVariable long id,Principal user) {
        return ResponseEntity.status(ledger.cancel(user.getName(),id)?204:404).build();
    }

    @GetMapping("/ops/deliveries")
    Object history() { return db.queryForList("select * from outbox left join deliveries using(id) left join receipts using(id) order by id desc limit 100"); }

    @PostMapping("/ops/replay/{id}")
    Object replay(@PathVariable long id) {
        return db.update("update deliveries set status='pending',due=now() where id=? and status='dead'",id);
    }

    @ExceptionHandler({Ledger.Conflict.class,org.springframework.dao.DuplicateKeyException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    Object conflict() { return Map.of("code","BOOKING_OR_IMPORT_CONFLICT"); }

    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    Object invalid() { return Map.of("code","INVALID_INPUT"); }
}
