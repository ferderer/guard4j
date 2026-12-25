package dev.guard4j.error;

/**
 * Framework-agnostic HTTP status of an error. The constants are the statuses of Guard4j's own
 * errors; any other is {@code new HttpStatus(418)}.
 *
 * @param value the status code, e.g. 404
 */
public record HttpStatus(int value) {

    public static final HttpStatus BAD_REQUEST = new HttpStatus(400);
    public static final HttpStatus UNAUTHORIZED = new HttpStatus(401);
    public static final HttpStatus FORBIDDEN = new HttpStatus(403);
    public static final HttpStatus NOT_FOUND = new HttpStatus(404);
    public static final HttpStatus METHOD_NOT_ALLOWED = new HttpStatus(405);
    public static final HttpStatus NOT_ACCEPTABLE = new HttpStatus(406);
    public static final HttpStatus CONFLICT = new HttpStatus(409);
    public static final HttpStatus GONE = new HttpStatus(410);
    public static final HttpStatus PAYLOAD_TOO_LARGE = new HttpStatus(413);
    public static final HttpStatus UNSUPPORTED_MEDIA_TYPE = new HttpStatus(415);
    public static final HttpStatus UNPROCESSABLE_ENTITY = new HttpStatus(422);
    public static final HttpStatus TOO_MANY_REQUESTS = new HttpStatus(429);

    public static final HttpStatus INTERNAL_SERVER_ERROR = new HttpStatus(500);
    public static final HttpStatus NOT_IMPLEMENTED = new HttpStatus(501);
    public static final HttpStatus BAD_GATEWAY = new HttpStatus(502);
    public static final HttpStatus SERVICE_UNAVAILABLE = new HttpStatus(503);
    public static final HttpStatus GATEWAY_TIMEOUT = new HttpStatus(504);
}
