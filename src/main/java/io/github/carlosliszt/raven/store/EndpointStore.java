package io.github.carlosliszt.raven.store;

import io.github.carlosliszt.raven.RavenProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class EndpointStore {

    private static final String SELECT = """
            select e.*,
                (select count(*) from deliveries d where d.endpoint_id = e.id and d.status = 'PENDING') as pending,
                (select count(*) from deliveries d where d.endpoint_id = e.id and d.status = 'FAILED') as failed
            from endpoints e""";

    private final JdbcClient jdbc;
    private final int pauseAfter;

    EndpointStore(JdbcClient jdbc, RavenProperties properties) {
        this.jdbc = jdbc;
        this.pauseAfter = properties.pauseAfter();
    }

    public Endpoint create(String url, String description, List<String> events, String secret) {
        String id = Ids.create("ep");
        jdbc.sql("""
                        insert into endpoints (id, url, description, events, secret)
                        values (:id, :url, :description, :events, :secret)""")
                .param("id", id).param("url", url).param("description", description)
                .param("events", events.toArray(String[]::new)).param("secret", secret)
                .update();
        return find(id).orElseThrow();
    }

    public List<Endpoint> list() {
        return jdbc.sql(SELECT + " order by e.created_at, e.id").query(this::map).list();
    }

    public Optional<Endpoint> find(String id) {
        return jdbc.sql(SELECT + " where e.id = :id").param("id", id).query(this::map).optional();
    }

    public boolean setEnabled(String id, boolean enabled) {
        return jdbc.sql("update endpoints set enabled = :enabled, failures = 0, paused_until = null where id = :id")
                .param("enabled", enabled).param("id", id).update() > 0;
    }

    public boolean delete(String id) {
        return jdbc.sql("delete from endpoints where id = :id").param("id", id).update() > 0;
    }

    private Endpoint map(ResultSet row, int index) throws SQLException {
        int failures = row.getInt("failures");
        return new Endpoint(row.getString("id"), row.getString("url"), row.getString("description"),
                List.of((String[]) row.getArray("events").getArray()), row.getBoolean("enabled"),
                failures >= pauseAfter, failures, row.getInt("pending"), row.getInt("failed"),
                row.getTimestamp("created_at").toInstant());
    }
}
