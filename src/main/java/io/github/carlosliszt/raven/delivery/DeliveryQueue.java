package io.github.carlosliszt.raven.delivery;

import io.github.carlosliszt.raven.RavenProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The queue is the {@code deliveries} table. A claim is a lease: if the worker dies, the delivery becomes available
 * again when the lease ends. Endpoint rows are always locked before delivery rows.
 */
@Repository
public class DeliveryQueue {

    private final JdbcClient jdbc;
    private final RavenProperties properties;
    private final long leaseMillis;

    /**
     * @param failures failures in a row
     */
    private record Turn(String endpointId, int failures) {
    }

    DeliveryQueue(JdbcClient jdbc, RavenProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.leaseMillis = properties.timeout().multipliedBy(3).toMillis();
    }

    /** Claims deliveries of the endpoint that has waited the longest for its turn. */
    @Transactional
    public List<Job> claim(int limit) {
        Optional<Turn> turn = nextEndpoint();
        if (turn.isEmpty()) return List.of();
        String endpoint = turn.get().endpointId();
        jdbc.sql("update endpoints set last_claimed_at = clock_timestamp() where id = :id").param("id", endpoint).update();

        // Counted again now that the endpoint is locked, since another instance may have claimed in between.
        int running = jdbc.sql("""
                        select count(*) from deliveries
                        where endpoint_id = :endpoint and status = 'PENDING' and lease_until > clock_timestamp()""")
                .param("endpoint", endpoint).query(Integer.class).single();
        int free = Math.min(limit, allowed(turn.get().failures()) - running);
        if (free <= 0) return List.of();
        return jdbc.sql("""
                        with claimed as (
                            update deliveries set
                                attempts = attempts + 1,
                                lease_until = clock_timestamp() + :lease * interval '1 millisecond'
                            where id in (
                                select id from deliveries
                                where endpoint_id = :endpoint and status = 'PENDING' and next_attempt_at <= clock_timestamp()
                                  and (lease_until is null or lease_until <= clock_timestamp())
                                order by next_attempt_at, id
                                limit :limit
                                for update skip locked)
                            returning id, attempts, endpoint_id, message_id)
                        select c.id, c.attempts, c.endpoint_id, e.url, e.secret, c.message_id, m.body, m.created_at
                        from claimed c join endpoints e on e.id = c.endpoint_id join messages m on m.id = c.message_id
                        order by c.id""")
                .param("lease", leaseMillis).param("endpoint", endpoint).param("limit", free)
                .query((row, index) -> new Job(row.getLong(1), row.getInt(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getString(6), row.getString(7), row.getTimestamp(8).toInstant()))
                .list();
    }

    private Optional<Turn> nextEndpoint() {
        return jdbc.sql("""
                        select e.id, e.failures from endpoints e
                        where e.enabled and (e.paused_until is null or e.paused_until <= clock_timestamp())
                          and exists (
                            select 1 from deliveries d
                            where d.endpoint_id = e.id and d.status = 'PENDING' and d.next_attempt_at <= clock_timestamp()
                              and (d.lease_until is null or d.lease_until <= clock_timestamp()))
                          and (
                            select count(*) from deliveries d
                            where d.endpoint_id = e.id and d.status = 'PENDING' and d.lease_until > clock_timestamp()
                          ) < case when e.failures >= :pauseAfter then 1 else :max end
                        order by e.last_claimed_at nulls first
                        limit 1
                        for no key update skip locked""")
                .param("pauseAfter", properties.pauseAfter()).param("max", properties.maxPerEndpoint())
                .query((row, index) -> new Turn(row.getString(1), row.getInt(2)))
                .optional();
    }

    /** An endpoint that keeps failing is probed with one delivery at a time. */
    private int allowed(int failures) {
        return failures >= properties.pauseAfter() ? 1 : properties.maxPerEndpoint();
    }

    @Transactional
    public void complete(Job job, Result result) {
        if (result.success()) succeed(job);
        else fail(job, result);
        jdbc.sql("""
                        insert into attempts (delivery_id, number, duration_ms, status_code, error)
                        select id, :number, :duration, cast(:status as int), cast(:error as text)
                        from deliveries where id = :id
                        on conflict do nothing""")
                .param("id", job.deliveryId()).param("number", job.attempt())
                .param("duration", result.duration().toMillis())
                .param("status", result.statusCode()).param("error", result.error())
                .update();
    }

    private void succeed(Job job) {
        int failures = lockFailures(job.endpointId());
        if (failures > 0) {
            jdbc.sql("update endpoints set failures = 0, paused_until = null where id = :id")
                    .param("id", job.endpointId()).update();
        }
        // Accepted even from an expired lease: the endpoint has the message, so it must not be sent again.
        jdbc.sql("""
                        update deliveries set status = 'DELIVERED', lease_until = null, last_error = null,
                            finished_at = clock_timestamp()
                        where id = :id and status <> 'DELIVERED'""")
                .param("id", job.deliveryId()).update();
        if (failures >= properties.pauseAfter()) releaseWaiting(job.endpointId());
    }

    private void fail(Job job, Result result) {
        int failures = lockFailures(job.endpointId()) + 1;
        long pause = failures < properties.pauseAfter() ? 0
                : Backoff.delay(failures - properties.pauseAfter() + 1, properties.baseDelay(), properties.maxPause()).toMillis();
        jdbc.sql("""
                        update endpoints set failures = :failures, enabled = enabled and not :gone,
                            paused_until = case when :pause > 0 then clock_timestamp() + :pause * interval '1 millisecond' end
                        where id = :id""")
                .param("failures", failures).param("gone", result.gone()).param("pause", pause)
                .param("id", job.endpointId()).update();
        jdbc.sql("""
                        update deliveries set lease_until = null, last_error = :error,
                            next_attempt_at = clock_timestamp() + :delay * interval '1 millisecond',
                            status = case when attempts >= attempt_limit then 'FAILED' else 'PENDING' end,
                            finished_at = case when attempts >= attempt_limit then clock_timestamp() end
                        where id = :id and attempts = :attempt and status = 'PENDING'""")
                .param("error", result.error()).param("delay", retryDelay(job, result).toMillis())
                .param("id", job.deliveryId()).param("attempt", job.attempt()).update();
    }

    private Duration retryDelay(Job job, Result result) {
        Duration delay = Backoff.delay(job.attempt(), properties.baseDelay(), properties.maxDelay());
        if (result.retryAfter() == null || result.retryAfter().compareTo(delay) <= 0) return delay;
        return result.retryAfter().compareTo(properties.maxDelay()) < 0 ? result.retryAfter() : properties.maxDelay();
    }

    private int lockFailures(String endpoint) {
        return jdbc.sql("select failures from endpoints where id = :id for no key update")
                .param("id", endpoint).query(Integer.class).optional().orElse(0);
    }

    /** Makes everything that waits for this endpoint due now. */
    public void releaseWaiting(String endpoint) {
        jdbc.sql("""
                        update deliveries set next_attempt_at = clock_timestamp()
                        where endpoint_id = :id and status = 'PENDING' and next_attempt_at > clock_timestamp()""")
                .param("id", endpoint).update();
    }
}
