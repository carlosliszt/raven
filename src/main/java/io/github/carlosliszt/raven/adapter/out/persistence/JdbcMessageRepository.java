/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.persistence;

import io.github.carlosliszt.raven.application.port.out.MessageRepository;
import io.github.carlosliszt.raven.domain.message.Message;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Optional;

/**
 * Messages in PostgreSQL.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Repository
class JdbcMessageRepository implements MessageRepository {

    private static final int DELETE_BATCH = 1000;

    private final JdbcClient jdbc;

    JdbcMessageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean save(Message message) {
        return jdbc.sql("""
                        insert into messages (id, type, body, idempotency_key, fingerprint, created_at)
                        values (:id, :type, :body, cast(:key as text), :fingerprint, :createdAt)
                        on conflict (idempotency_key) do nothing""")
                .param("id", message.id()).param("type", message.type()).param("body", message.body())
                .param("key", message.idempotencyKey()).param("fingerprint", message.fingerprint())
                .param("createdAt", Timestamp.from(message.createdAt()))
                .update() > 0;
    }

    @Override
    public Optional<Message> find(String id) {
        return jdbc.sql("select * from messages where id = :id").param("id", id)
                .query(JdbcMessageRepository::map).optional();
    }

    @Override
    public Optional<Message> findByKey(String idempotencyKey) {
        return jdbc.sql("select * from messages where idempotency_key = :key").param("key", idempotencyKey)
                .query(JdbcMessageRepository::map).optional();
    }

    @Override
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

    private static Message map(ResultSet row, int index) throws SQLException {
        return new Message(row.getString("id"), row.getString("type"), row.getString("body"),
                row.getString("idempotency_key"), row.getString("fingerprint"), Columns.instant(row, "created_at"));
    }
}
