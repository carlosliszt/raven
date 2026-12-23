/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.persistence;

import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.delivery.DeliveryStatus;
import io.github.carlosliszt.raven.domain.message.Message;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Deliveries in PostgreSQL.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Repository
class JdbcDeliveryRepository implements DeliveryRepository {

    private static final String SELECT = "select d.*, m.type from deliveries d join messages m on m.id = d.message_id";

    private final JdbcClient jdbc;

    JdbcDeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int createFor(Message message, int attemptLimit) {
        return jdbc.sql("""
                        insert into deliveries (message_id, endpoint_id, attempt_limit)
                        select :id, id, :limit from endpoints
                        where enabled and (events = '{}' or :type = any(events))""")
                .param("id", message.id()).param("limit", attemptLimit).param("type", message.type())
                .update();
    }

    @Override
    public List<Delivery> ofMessage(String messageId) {
        return jdbc.sql(SELECT + " where d.message_id = :id order by d.id").param("id", messageId)
                .query(JdbcDeliveryRepository::map).list();
    }

    @Override
    public List<Delivery> failedOf(String endpointId, int limit) {
        return jdbc.sql(SELECT + " where d.status = 'FAILED' and d.endpoint_id = :id order by d.id desc limit :limit")
                .param("id", endpointId).param("limit", limit)
                .query(JdbcDeliveryRepository::map).list();
    }

    @Override
    public int retryFailed(String endpointId, int extraAttempts) {
        return jdbc.sql("""
                        update deliveries set status = 'PENDING', attempt_limit = attempts + :extra,
                            next_attempt_at = clock_timestamp(), finished_at = null
                        where endpoint_id = :id and status = 'FAILED'""")
                .param("extra", extraAttempts).param("id", endpointId).update();
    }

    @Override
    public long count(DeliveryStatus status) {
        return jdbc.sql("select count(*) from deliveries where status = :status").param("status", status.name())
                .query(Long.class).single();
    }

    private static Delivery map(ResultSet row, int index) throws SQLException {
        DeliveryStatus status = DeliveryStatus.valueOf(row.getString("status"));
        return new Delivery(row.getLong("id"), row.getString("message_id"), row.getString("type"),
                row.getString("endpoint_id"), status, row.getInt("attempts"), row.getString("last_error"),
                status == DeliveryStatus.PENDING ? Columns.instant(row, "next_attempt_at") : null,
                Columns.instant(row, "finished_at"));
    }
}
