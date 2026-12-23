/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.persistence;

import io.github.carlosliszt.raven.application.port.out.EndpointRepository;
import io.github.carlosliszt.raven.domain.endpoint.Endpoint;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;
import io.github.carlosliszt.raven.domain.endpoint.PausePolicy;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

/**
 * Endpoints in PostgreSQL.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Repository
class JdbcEndpointRepository implements EndpointRepository {

    private static final String SELECT = """
            select e.*,
                (select count(*) from deliveries d where d.endpoint_id = e.id and d.status = 'PENDING') as pending,
                (select count(*) from deliveries d where d.endpoint_id = e.id and d.status = 'FAILED') as failed
            from endpoints e""";

    private final JdbcClient jdbc;
    private final PausePolicy pauses;

    JdbcEndpointRepository(JdbcClient jdbc, PausePolicy pauses) {
        this.jdbc = jdbc;
        this.pauses = pauses;
    }

    @Override
    public void save(Endpoint endpoint, String secret) {
        jdbc.sql("""
                        insert into endpoints (id, url, description, events, secret, created_at)
                        values (:id, :url, :description, :events, :secret, :createdAt)""")
                .param("id", endpoint.id()).param("url", endpoint.url()).param("description", endpoint.description())
                .param("events", endpoint.events().toArray(String[]::new)).param("secret", secret)
                .param("createdAt", Timestamp.from(endpoint.createdAt()))
                .update();
    }

    @Override
    public List<EndpointStatus> list() {
        return jdbc.sql(SELECT + " order by e.created_at, e.id").query(this::map).list();
    }

    @Override
    public Optional<EndpointStatus> find(String id) {
        return jdbc.sql(SELECT + " where e.id = :id").param("id", id).query(this::map).optional();
    }

    @Override
    public boolean setEnabled(String id, boolean enabled) {
        return jdbc.sql("update endpoints set enabled = :enabled, failures = 0, paused_until = null where id = :id")
                .param("enabled", enabled).param("id", id).update() > 0;
    }

    @Override
    public boolean delete(String id) {
        return jdbc.sql("delete from endpoints where id = :id").param("id", id).update() > 0;
    }

    private EndpointStatus map(ResultSet row, int index) throws SQLException {
        Endpoint endpoint = new Endpoint(row.getString("id"), row.getString("url"), row.getString("description"),
                List.of((String[]) row.getArray("events").getArray()), row.getBoolean("enabled"),
                row.getInt("failures"), Columns.instant(row, "created_at"));
        return new EndpointStatus(endpoint, pauses.isPaused(endpoint.failures()), row.getInt("pending"),
                row.getInt("failed"));
    }
}
