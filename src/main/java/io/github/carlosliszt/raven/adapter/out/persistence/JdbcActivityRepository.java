/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.persistence;

import io.github.carlosliszt.raven.application.port.out.ActivityRepository;
import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Reads recent activity from the attempts table.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Repository
class JdbcActivityRepository implements ActivityRepository {

    private final JdbcClient jdbc;

    JdbcActivityRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ActivitySecond> lastSeconds(int seconds) {
        return jdbc.sql("""
                        select s.at, count(a.at) filter (where a.error is null) as delivered, count(a.error) as failed
                        from generate_series(date_trunc('second', now()) - :seconds * interval '1 second',
                            date_trunc('second', now()) - interval '1 second', interval '1 second') as s(at)
                        left join attempts a on a.at >= s.at and a.at < s.at + interval '1 second'
                        group by s.at order by s.at""")
                .param("seconds", seconds)
                .query((row, index) -> new ActivitySecond(row.getTimestamp(1).toInstant(), row.getInt(2), row.getInt(3)))
                .list();
    }

    @Override
    public List<Attempt> latestAttempts(int limit) {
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
}
