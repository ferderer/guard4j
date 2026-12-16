# Guard4j Error Definition Guide

Kompakte Referenz für das Definieren von Fehlern, Ausnahmen und Business-Events nach dem Guard4j-Pattern.

---

## Das Modell

Guard4j trennt Fehler in orthogonale Dimensionen. Jede ist ein eigenes Interface — du kombinierst nur, was du brauchst.

| Interface | Methode(n) | Zweck |
|-----------|-----------|-------|
| `Guard4jError` | `name()`, `message()`, `code()` | Identifikation. Jeder Fehler hat das. |
| `WebError extends Guard4jError` | `httpStatus()` | HTTP-Status-Mapping. Nur für Web-Apps. |
| `Categorizable` | `category()`, `isRetryable()` | Klassifizierung + Retry-Logik. |
| `Severable` | `severity()` | Severity für Logging und Alerting. |

**Typische Kombinationen:**

```java
// Web-App mit voller Klassifizierung (häufigster Fall)
implements WebError, Categorizable, Severable

// CLI/Batch ohne HTTP
implements Guard4jError, Categorizable, Severable

// Minimal (z.B. interne Validierung ohne Metriken)
implements Guard4jError, Categorizable
```

---

## Error-Enum definieren

### Schritt 1: Bounded Contexts identifizieren

Jeder Bounded Context definiert seine fachlichen Fehler in einem eigenen Enum (ADR-004).
Technische Fehler definiert die Plattform einmal. Der Bestellkontext verwendet zum Beispiel
`OrderError.ORDER_ALREADY_SHIPPED` für eine Geschäftsregel und `CoreError.DATABASE_UNAVAILABLE`
für einen vorübergehenden Datenbankausfall.

### Schritt 2: Für jeden Fehler vier Entscheidungen treffen

| Frage | Optionen |
|-------|----------|
| **HTTP-Status?** | 400, 404, 409, 422, 429, 500, 502, 503, 504 |
| **Message?** | Kurz, spezifisch, für den Client lesbar |
| **severity?** | `INFO` (erwartbar), `WARN` (unerwartet aber handhabbar), `ERROR` (kaputt) |
| **Category?** | `BUSINESS`, `VALIDATION`, `SECURITY`, `SYSTEM`, `INTERNAL`, `EXTERNAL` |

**Faustregeln für severity:**
- `INFO` — "Das passiert im Normalbetrieb" (Not Found, Market Closed)
- `WARN` — "Das sollte nicht oft passieren" (Rate Limit, Auth-Fehler)
- `ERROR` — "Da ist etwas kaputt" (DB-Fehler, Render-Fehler)

**Faustregeln für Category:**
- `BUSINESS` / `VALIDATION` / `SECURITY` / `INTERNAL` → **nicht retryable**
- `SYSTEM` / `EXTERNAL` → **retryable**
- `SYSTEM` nur für vorübergehende Infrastruktur-Fehler; Bugs, Fehlkonfiguration und Nicht-Implementiertes sind `INTERNAL` (ADR-002)

### Schritt 3: Enum schreiben

```java
package com.example.orders;

import dev.guard4j.error.*;

public enum OrderError implements WebError, Categorizable, Severable {

    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND,
        "Order not found", Severity.INFO, Category.BUSINESS),

    ORDER_ALREADY_SHIPPED(HttpStatus.CONFLICT,
        "Order has already been shipped", Severity.WARN, Category.BUSINESS);

    private final HttpStatus httpStatus;
    private final String message;
    private final Severity severity;
    private final Category category;

    OrderError(HttpStatus httpStatus, String message,
               Severity severity, Category category) {
        this.httpStatus = httpStatus;
        this.message = message;
        this.severity = severity;
        this.category = category;
    }

    @Override public HttpStatus httpStatus() { return httpStatus; }
    @Override public String message() { return message; }
    @Override public Severity severity() { return severity; }
    @Override public Category category() { return category; }
}
```

---

## Fehler werfen

```java
// Einfach
throw new Guard4jException(OrderError.ORDER_NOT_FOUND);

// Mit Kontext
throw new Guard4jException(OrderError.ORDER_NOT_FOUND)
    .with("orderId", orderId);

// Bei einem vorübergehenden Ausfall den Plattformfehler mit Ursache verwenden
throw new Guard4jException(CoreError.DATABASE_UNAVAILABLE, ex);
```

Die JSON-Response (via Guard4j Spring ExceptionHandler):

```json
{
  "timestamp": 1757259045123,
  "status": 404,
  "error": {
    "name": "ORDER_NOT_FOUND",
    "code": "order-not-found",
    "message": "Order not found",
    "category": "BUSINESS",
    "httpStatus": 404,
    "retryable": false,
    "severity": "INFO"
  },
  "data": {
    "orderId": "abc-123"
  },
  "fields": null
}
```

`error` enthält alle Dimensionen des Enums, auch eigene Dimensionen der Anwendung (ADR-008). Der Request-Pfad wird nur geloggt, nicht an den Client geschickt.

---

## Business-Events emittieren

Events sind Records, die `ObservableEvent` implementieren. Der Emitter routet sie gleichzeitig als Metrik und Log-Eintrag.

### Event definieren

```java
public record OrderPlacedEvent(String orderId, BigDecimal total)
    implements ObservableEvent {}

public record PaymentFailedEvent(String orderId, String reason)
    implements ObservableEvent {}
```

Der Processor leitet den Event-Typ ausschließlich aus dem Klassennamen ab. Jeder Typ bekommt einen eigenen Record:
`OrderPlacedEvent` → `order-placed-event`

### Event emittieren

```java
public class OrderService {
    private static final Emitter events = Guard4j.getEmitter(OrderService.class);

    public Order placeOrder(CreateOrderRequest request) {
        Order order = createOrder(request);
        events.info(new OrderPlacedEvent(order.getId(), order.getTotal()));
        return order;
    }
}
```

Die Severity bestimmt die Emitter-Methode (`info`, `warn`, `error`), nicht das Event selbst.

### Was rauskommt

Pro Event-Aufruf erzeugt der Guard4j-Processor gleichzeitig:

- **Metrik:** `guard4j_events_total{event_type="order-placed-event",level="info"}` (in Prometheus-Schreibweise)
- **Log:** `Guard4j event: order-placed-event {orderId=…, total=…}` am Logger von `OrderService`; die Felder liegen zusätzlich als `guard4j.event.data.*` in der MDC

Details: [OBSERVABILITY.md](../../guard4j-spring/OBSERVABILITY.md).

---

## Checkliste für neue Projekte

1. **Ein fachliches Enum pro Bounded Context**
2. **Technische Fehler der Plattform wiederverwenden**, nicht im Fach-Enum wiederholen
3. **Kontext via `.with()`** — nicht in die Message hineinformatieren. Die Werte gehen an den Client, also nichts Internes hineinlegen
4. **Events als Records** — ein Record pro Geschäftsvorfall
5. **severity am Emitter**, nicht am Event — `events.info(...)` vs. `events.error(...)`

---

## Referenz: Category → Retry-Verhalten

| Category | Retryable | Typische Fehler |
|----------|-----------|----------------|
| `BUSINESS` | Nein | Not Found, Conflict, Regelverletzung |
| `VALIDATION` | Nein | Ungültige Eingabe, fehlendes Feld |
| `SECURITY` | Nein | Auth-Fehler, Zugriff verweigert |
| `SYSTEM` | Ja | DB-Verbindung weg, Überlast, Rate Limit |
| `INTERNAL` | Nein | Unerwartete Exception (Bug), Konfigurationsfehler, nicht implementiert |
| `EXTERNAL` | Ja | Timeout, Service unavailable |

## Referenz: severity → Logging und Alerting

| severity | Logging | Alerting |
|-------|---------|----------|
| `INFO` | Standard | Kein Alert |
| `WARN` | Standard | Während Geschäftszeiten prüfen |
| `ERROR` | Standard | Sofortige Aufmerksamkeit |
| `FATAL` | Standard | 24/7, sofort |
