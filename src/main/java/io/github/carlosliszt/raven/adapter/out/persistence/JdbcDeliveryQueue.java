/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.persistence;

import io.github.carlosliszt.raven.application.port.out.DeliveryQueue;
import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;
import io.github.carlosliszt.raven.domain.endpoint.PausePolicy;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Queue on the deliveries table. {@code skip locked} keeps workers from waiting for each other.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Repository
class JdbcDeliveryQueue implements DeliveryQueue {

    private final JdbcClient jdbc;
    private final PausePolicy pauses;

    JdbcDeliveryQueue(JdbcClient jdbc, PausePolicy pauses) {
        this.jdbc = jdbc;
        this.pauses = pauses;
    }

    @Override
    public Optional<Turn> lockNextEndpoint() {
        Optional<Turn> turn = jdbc.sql("""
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
                .param("pauseAfter", pauses.pauseAfter()).param("max", pauses.maxPerEndpoint())
                .query((row, index) -> new Turn(row.getString(1), row.getInt(2)))
                .optional();
        turn.ifPresent(next -> jdbc.sql("update endpoints set last_claimed_at = clock_timestamp() where id = :id")
                .param("id", next.endpointId()).update());
        return turn;
    }

    @Override
    public int running(String endpointId) {
        return jdbc.sql("""
                        select count(*) from deliveries
                        where endpoint_id = :endpoint and status = 'PENDING' and lease_until > clock_timestamp()""")
                .param("endpoint", endpointId).query(Integer.class).single();
    }

    @Override
    public List<DeliveryJob> claim(String endpointId, int limit, Duration lease) {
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
                            returning id, attempts, attempt_limit, endpoint_id, message_id)
                        select c.*, e.url, e.secret, m.body, m.created_at
                        from claimed c join endpoints e on e.id = c.endpoint_id join messages m on m.id = c.message_id
                        order by c.id""")
                .param("lease", lease.toMillis()).param("endpoint", endpointId).param("limit", limit)
                .query((row, index) -> new DeliveryJob(row.getLong("id"), row.getInt("attempts"),
                        row.getInt("attempt_limit"), endpointId, row.getString("url"), row.getString("secret"),
                        row.getString("message_id"), row.getString("body"), Columns.instant(row, "created_at")))
                .list();
    }

    @Override
    public int lockFailures(String endpointId) {
        return jdbc.sql("select failures from endpoints where id = :id for no key update")
                .param("id", endpointId).query(Integer.class).optional().orElse(0);
    }

    @Override
    public void clearFailures(String endpointId) {
        jdbc.sql("update endpoints set failures = 0, paused_until = null where id = :id")
                .param("id", endpointId).update();
    }

    @Override
    public void saveFailures(String endpointId, int failures, Duration pause) {
        jdbc.sql("""
                        update endpoints set failures = :failures,
                            paused_until = case when :pause > 0 then clock_timestamp() + :pause * interval '1 millisecond' end
                        where id = :id""")
                .param("failures", failures).param("pause", pause.toMillis()).param("id", endpointId).update();
    }

    @Override
    public void disable(String endpointId) {
        jdbc.sql("update endpoints set enabled = false where id = :id").param("id", endpointId).update();
    }

    @Override
    public void markDelivered(DeliveryJob job) {
        jdbc.sql("""
                        update deliveries set status = 'DELIVERED', lease_until = null, last_error = null,
                            finished_at = clock_timestamp()
                        where id = :id and status <> 'DELIVERED'""")
                .param("id", job.deliveryId()).update();
    }

    @Override
    public void reschedule(DeliveryJob job, String error, Duration delay) {
        jdbc.sql("""
                        update deliveries set lease_until = null, last_error = :error,
                            next_attempt_at = clock_timestamp() + :delay * interval '1 millisecond'
                        where id = :id and attempts = :attempt and status = 'PENDING'""")
                .param("error", error).param("delay", delay.toMillis())
                .param("id", job.deliveryId()).param("attempt", job.attempt()).update();
    }

    @Override
    public void giveUp(DeliveryJob job, String error) {
        jdbc.sql("""
                        update deliveries set status = 'FAILED', lease_until = null, last_error = :error,
                            finished_at = clock_timestamp()
                        where id = :id and attempts = :attempt and status = 'PENDING'""")
                .param("error", error).param("id", job.deliveryId()).param("attempt", job.attempt()).update();
    }

    @Override
    public void recordAttempt(DeliveryJob job, DeliveryResult result) {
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

    @Override
    public void releaseWaiting(String endpointId) {
        jdbc.sql("""
                        update deliveries set next_attempt_at = clock_timestamp()
                        where endpoint_id = :id and status = 'PENDING' and next_attempt_at > clock_timestamp()""")
                .param("id", endpointId).update();
    }
}
