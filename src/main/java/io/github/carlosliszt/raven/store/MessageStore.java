package io.github.carlosliszt.raven.store;

import io.github.carlosliszt.raven.RavenProperties;
import io.github.carlosliszt.raven.store.Message.Delivery;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class MessageStore {

    private static final int DELETE_BATCH = 1000;
    private static final String SELECT_DELIVERIES =
            "select d.*, m.type from deliveries d join messages m on m.id = d.message_id";

    private final JdbcClient jdbc;
    private final int maxAttempts;

    /**
     * @param created     whether this call stored the message, instead of finding one with the same key
     * @param fingerprint of the message that is stored
     */
    public record Published(String id, boolean created, String fingerprint, int deliveries) {
    }

    MessageStore(JdbcClient jdbc, RavenProperties properties) {
        this.jdbc = jdbc;
        this.maxAttempts = properties.maxAttempts();
    }

    /**
     * Stores the message and its deliveries together, so an accepted message is never left without them.
     *
     * @param key idempotency key; may be {@code null}
     */
    @Transactional
    public Published publish(String type, String body, String key, String fingerprint) {
        String id = Ids.create("msg");
        int created = jdbc.sql("""
                        insert into messages (id, type, body, idempotency_key, fingerprint)
                        values (:id, :type, :body, cast(:key as text), :fingerprint)
                        on conflict (idempotency_key) do nothing""")
                .param("id", id).param("type", type).param("body", body).param("key", key)
                .param("fingerprint", fingerprint)
                .update();
        if (created == 0) return existing(key);
        int deliveries = jdbc.sql("""
                        insert into deliveries (message_id, endpoint_id, attempt_limit)
                        select :id, id, :limit from endpoints
                        where enabled and (events = '{}' or :type = any(events))""")
                .param("id", id).param("limit", maxAttempts).param("type", type)
                .update();
        return new Published(id, true, fingerprint, deliveries);
    }

    private Published existing(String key) {
        return jdbc.sql("""
                        select id, fingerprint, (select count(*) from deliveries d where d.message_id = m.id)
                        from messages m where idempotency_key = :key""")
                .param("key", key)
                .query((row, index) -> new Published(row.getString(1), false, row.getString(2), row.getInt(3)))
                .single();
    }

    public Optional<Message> find(String id) {
        return jdbc.sql("select * from messages where id = :id").param("id", id)
                .query((row, index) -> new Message(id, row.getString("type"), row.getString("body"),
                        instant(row, "created_at"), deliveries(id)))
                .optional();
    }

    private List<Delivery> deliveries(String message) {
        return jdbc.sql(SELECT_DELIVERIES + " where d.message_id = :id order by d.id").param("id", message)
                .query(MessageStore::mapDelivery).list();
    }

    public List<Delivery> failed(String endpoint, int limit) {
        return jdbc.sql(SELECT_DELIVERIES + """
                         where d.status = 'FAILED' and d.endpoint_id = :endpoint
                        order by d.id desc limit :limit""")
                .param("endpoint", endpoint).param("limit", limit)
                .query(MessageStore::mapDelivery).list();
    }

    /** Gives every failed delivery of an endpoint a new set of attempts. */
    public int retryFailed(String endpoint) {
        return jdbc.sql("""
                        update deliveries set status = 'PENDING', attempt_limit = attempts + :limit,
                            next_attempt_at = clock_timestamp(), finished_at = null
                        where endpoint_id = :endpoint and status = 'FAILED'""")
                .param("limit", maxAttempts).param("endpoint", endpoint).update();
    }

    /** Deletes old messages, except the ones still being delivered. */
    public int deleteOlderThan(Duration age) {
        int total = 0;
        for (int deleted = DELETE_BATCH; deleted == DELETE_BATCH; total += deleted) {
            deleted = jdbc.sql("""
                            delete from messages where id in (
                                select id from messages m
                                where created_at < clock_timestamp() - :age * interval '1 millisecond'
                                  and not exists (
                                    select 1 from deliveries d where d.message_id = m.id and d.status = 'PENDING')
                                limit :batch)""")
                    .param("age", age.toMillis()).param("batch", DELETE_BATCH).update();
        }
        return total;
    }

    private static Delivery mapDelivery(ResultSet row, int index) throws SQLException {
        boolean pending = row.getString("status").equals("PENDING");
        return new Delivery(row.getLong("id"), row.getString("message_id"), row.getString("type"),
                row.getString("endpoint_id"), row.getString("status"), row.getInt("attempts"),
                row.getString("last_error"), pending ? instant(row, "next_attempt_at") : null,
                instant(row, "finished_at"));
    }

    static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp timestamp = row.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
