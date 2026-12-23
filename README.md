# ⛧ raven

**Webhook delivery service.** Your application publishes an event once, and raven delivers it to every endpoint that
wants it, even if some of them are down for hours.

![Java 17](https://img.shields.io/badge/Java-17-8b0000?style=flat-square)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-8b0000?style=flat-square)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-8b0000?style=flat-square)
![MIT](https://img.shields.io/badge/license-MIT-8b0000?style=flat-square)

<p align="center">
  <img src="docs/dashboard.gif" width="900" alt="Dashboard: one endpoint goes down, its messages wait while the others keep receiving, and the queue empties when it comes back"><br>
  <sub>Real deliveries: "shipping" goes down, its messages wait, and they all arrive when it comes back.</sub>
</p>

- **Nothing is lost:** an accepted message is already in PostgreSQL. If raven is killed, another instance continues.
- **Retries:** failed deliveries wait longer each time, with some randomness so they don't all come back together.
- **Isolation:** an endpoint that keeps failing is paused and probed, without slowing down the others.
- **No duplicates on publish:** repeat a request with the same `Idempotency-Key` and the message is stored once.
- **Signed requests:** follows [Standard Webhooks](https://www.standardwebhooks.com), so receivers can use its libraries.
- **Many instances:** run as many as you want on the same database. There is no other queue to install.

## Try it

You only need JDK 17. This starts raven with a temporary PostgreSQL:

```
./gradlew bootTestRun
```

Open http://localhost:8080 and run the demo. It publishes orders to three receivers, takes one of them down for a while
and checks that every message arrived:

```
java -jar sample-receiver/build/libs/sample-receiver.jar
```

### With Docker

```
export RAVEN_API_KEY=choose-a-key
export RAVEN_ALLOW_PRIVATE_ADDRESSES=true   # only for the demo
docker compose up -d --build --wait
docker compose run --rm --use-aliases demo
```

The dashboard is at http://localhost:8080 and Grafana at http://localhost:3000.

## Using it

Register an endpoint. The answer has the `secret` that signs its requests, which is not shown again:

```
POST /api/endpoints
{"url": "https://example.com/webhooks", "description": "billing", "events": ["order.paid"]}
```

Leave `events` out to receive everything. Then publish:

```
POST /api/messages
Idempotency-Key: order-1001-paid
{"type": "order.paid", "data": {"order": 1001}}
```

The endpoint receives:

```
webhook-id: msg_0f8b...
webhook-timestamp: 1767225600
webhook-signature: v1,K5oZfzN95Z9U...

{"type": "order.paid", "timestamp": "2026-01-01T00:00:00Z", "data": {"order": 1001}}
```

Any 2xx answer means it was received. **The same message may arrive more than once**, for example if the answer is lost
on the way back, so receivers should ignore a `webhook-id` they already have.
[`Receiver`](sample-receiver/src/main/java/io/github/carlosliszt/raven/sample/Receiver.java) shows how to do that and
check the signature.

## How it works

The queue is a PostgreSQL table. The message and its deliveries are written in one transaction, and workers claim them
with `for update skip locked`, so two workers never pick the same one.

```mermaid
stateDiagram-v2
    [*] --> Waiting: published
    Waiting --> Sending: claimed by a worker
    Sending --> Delivered: 2xx
    Sending --> Waiting: failed, waits to try again
    Sending --> Waiting: worker died, lease ended
    Sending --> Failed: no attempts left
    Failed --> Waiting: retried by hand
    Delivered --> [*]
```

- **Claims are leases.** If a worker dies, its deliveries become available again after three times the timeout.
- **Late answers are safe.** Each claim has a number, so a slow worker can't undo what a newer one did.
- **Endpoints take turns.** Each one has a limit of deliveries at the same time, across all instances.
- **After 5 failures in a row** an endpoint is paused, then probed with one delivery at a time. When it answers,
  everything that was waiting goes out.
- **With the default settings** a delivery is tried 16 times in about 5 hours, or longer while its endpoint is paused.
- `Retry-After` is respected, and `410 Gone` disables the endpoint.

## Architecture

raven follows the hexagonal architecture: the rules don't know about HTTP, SQL or Spring, only about interfaces.

```mermaid
flowchart LR
    web[web] --> in
    worker[worker] --> in
    schedule[schedule] --> in
    subgraph core [Core]
        in([port.in]) --> service --> domain
        service --> out([port.out])
    end
    out --> persistence[persistence]
    out --> http[http]
    out --> json[json]
    out --> metrics[metrics]
```

| Package | |
|---|---|
| `domain` | Endpoints, messages, deliveries, and the rules for retries, pauses and signatures. Plain Java |
| `application.port.in` | What raven does: publish, manage endpoints, deliver |
| `application.port.out` | What it needs: storage, a queue, an HTTP sender, metrics |
| `application.service` | The use cases, written against the ports |
| `adapter.in` | REST API, delivery workers and scheduled tasks |
| `adapter.out` | PostgreSQL, HTTP client, JSON and Micrometer |
| `config` | Settings, and the only place that connects everything |

[`ArchitectureTest`](src/test/java/io/github/carlosliszt/raven/ArchitectureTest.java) fails the build if a package
uses something it shouldn't.

## API

Send the key as `Authorization: Bearer <key>` when one is set.

| Request | |
|---|---|
| `POST /api/messages` | Publishes a message. `202` if it is new, `200` if repeated, `409` if the key was used for another one |
| `GET /api/messages/{id}` | The message and the state of each delivery |
| `POST /api/endpoints` | Registers an endpoint |
| `GET /api/endpoints`, `GET /api/endpoints/{id}` | Endpoints, with what is waiting and what failed |
| `POST /api/endpoints/{id}/disable`, `/enable` | Stops or resumes deliveries |
| `GET /api/endpoints/{id}/failed` | Deliveries that ran out of attempts |
| `POST /api/endpoints/{id}/retry` | Tries them again |
| `DELETE /api/endpoints/{id}` | Removes the endpoint and its deliveries |
| `GET /actuator/prometheus` | Metrics |

## Settings

| Setting | Default | |
|---|---|---|
| `raven.api-key` | empty | Required to listen on anything other than localhost |
| `raven.allow-private-addresses` | `false` | Whether endpoints may point to internal addresses |
| `raven.workers` | `16` | Deliveries at the same time, per instance |
| `raven.max-per-endpoint` | `4` | Deliveries at the same time to one endpoint |
| `raven.timeout` | `10s` | Time an endpoint has to answer |
| `raven.max-attempts` | `16` | Attempts before giving up |
| `raven.base-delay`, `raven.max-delay` | `5s`, `1h` | First and longest wait between attempts |
| `raven.pause-after`, `raven.max-pause` | `5`, `1m` | Failures that pause an endpoint, and the longest wait between probes |
| `raven.max-payload` | `256KB` | Largest message |
| `raven.retention` | `30d` | How long finished messages are kept |

The database is set with `RAVEN_DB_URL`, `RAVEN_DB_USER` and `RAVEN_DB_PASSWORD`.

## Tests

```
./gradlew build
```

They run against a real PostgreSQL, downloaded by Gradle. Among other things, they kill the process in the middle of its
deliveries, run two instances on the same queue and have eight workers compete for it. CI also runs the demo with
Docker Compose.

## Limitations

- Messages may arrive out of order: a failed one is overtaken by the next.
- Secrets are stored as plain text in the database and can't be rotated yet.
- Internal addresses are checked right before connecting, but the name is looked up again to connect. If strangers can
  register endpoints, block the internal network in a firewall too.
- One API key for everything: there are no users or tenants.

## License

[MIT](LICENSE)
