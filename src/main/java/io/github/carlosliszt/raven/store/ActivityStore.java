package io.github.carlosliszt.raven.store;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** Read-only queries for the dashboard and the metrics. */
@Repository
public class ActivityStore {

    private final JdbcClient jdbc;

    public record Second(Instant at, int delivered, int failed) {
    }

    /**
     * @param error {@code null} if it was delivered
     */
    public record Attempt(Instant at, String type, String endpointId, int number, long durationMs, String error) {
    }

    ActivityStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** One entry per second, oldest first, without the current one. */
    public List<Second> lastSeconds(int seconds) {
        return jdbc.sql("""
                        select s.at, count(a.at) filter (where a.error is null) as delivered, count(a.error) as failed
                        from generate_series(date_trunc('second', now()) - :seconds * interval '1 second',
                            date_trunc('second', now()) - interval '1 second', interval '1 second') as s(at)
                        left join attempts a on a.at >= s.at and a.at < s.at + interval '1 second'
                        group by s.at order by s.at""")
                .param("seconds", seconds)
                .query((row, index) -> new Second(row.getTimestamp(1).toInstant(), row.getInt(2), row.getInt(3)))
                .list();
    }

    public List<Attempt> latest(int limit) {
        return jdbc.sql("""
                        select a.at, m.type, d.endpoint_id, a.number, a.duration_ms, a.error
                        from (select * from attempts order by at desc limit :limit) a
                        join deliveries d on d.id = a.delivery_id join messages m on m.id = d.message_id
                        order by a.at desc""")
                .param("limit", limit)
                .query((row, index) -> new Attempt(row.getTimestamp(1).toInstant(), row.getString(2), row.getString(3),
                        row.getInt(4), row.getLong(5), row.getString(6)))
                .list();
    }

    public long count(String status) {
        return jdbc.sql("select count(*) from deliveries where status = :status").param("status", status)
                .query(Long.class).single();
    }
}
