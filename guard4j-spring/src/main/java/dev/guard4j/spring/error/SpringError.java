package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severity;
import dev.guard4j.error.Severable;
import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;

/**
 * The errors that exist only through Spring or the HTTP protocol, and the finer ones the starter
 * tells apart in Spring's exceptions. Where an exception means what a {@link CoreError} means, it
 * maps to that value instead (ADR-005).
 */
public enum SpringError implements WebError, Categorizable, Severable {

    // === Spring Security (ADR-011) ===
    CREDENTIALS_EXPIRED(HttpStatus.UNAUTHORIZED, "Credentials have expired", Severity.INFO, Category.SECURITY),
    COMPROMISED_PASSWORD(HttpStatus.UNAUTHORIZED, "Password has been compromised", Severity.WARN, Category.SECURITY),
    CSRF_ERROR(HttpStatus.FORBIDDEN, "CSRF token invalid or missing", Severity.WARN, Category.SECURITY),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Request rejected", Severity.INFO, Category.VALIDATION),
    PASSWORD_POLICY(HttpStatus.BAD_REQUEST, "Password does not meet policy", Severity.INFO, Category.VALIDATION),

    // === HTTP protocol ===
    // A request that cannot be read is 400; field validation is CoreError.VALIDATION_FAILED, 422 (ADR-007).
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND, "Endpoint not found", Severity.INFO, Category.VALIDATION),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not allowed for this endpoint", Severity.WARN, Category.VALIDATION),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Requested media type is not available", Severity.INFO, Category.VALIDATION),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Request payload is too large", Severity.INFO, Category.VALIDATION),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type is not supported", Severity.INFO, Category.VALIDATION),
    MESSAGE_NOT_READABLE(HttpStatus.BAD_REQUEST, "Request body cannot be read", Severity.WARN, Category.VALIDATION),
    MISSING_PARAMETER(HttpStatus.BAD_REQUEST, "Required request parameter is missing", Severity.WARN, Category.VALIDATION),
    TYPE_MISMATCH(HttpStatus.BAD_REQUEST, "Parameter type mismatch", Severity.WARN, Category.VALIDATION),
    BINDING_ERROR(HttpStatus.BAD_REQUEST, "Request binding failed", Severity.WARN, Category.VALIDATION),

    // === System ===
    NOT_IMPLEMENTED(HttpStatus.NOT_IMPLEMENTED, "Feature not implemented", Severity.WARN, Category.INTERNAL),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Service temporarily unavailable", Severity.WARN, Category.SYSTEM);

    private final HttpStatus httpStatus;
    private final String message;
    private final Severity level;
    private final Category category;

    SpringError(HttpStatus httpStatus, String message, Severity level, Category category) {
        this.httpStatus = httpStatus;
        this.message = message;
        this.level = level;
        this.category = category;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public Severity severity() {
        return level;
    }

    @Override
    public Category category() {
        return category;
    }

    private static final String SPRING_SECURITY = "org.springframework.security.";

    /**
     * Map an exception to a {@link CoreError} or {@code SpringError} by its class and its superclasses.
     *
     * <p>The class names are matched exactly by {@link #byClassName(String)}, first for the
     * exception's own class, then for each superclass, so the most specific mapping wins
     * and an application subclass of a mapped exception maps like its parent. The result is
     * cached per exception class.
     *
     * <p>All 52 concrete exception classes of Spring Security 7.0 (core, web, OAuth2 client,
     * resource server and JOSE, ACL, LDAP) are mapped to grouped values (ADR-011). The
     * mapping uses class names, so none of these modules has to be on the classpath.
     * Unknown users, wrong passwords and locked, disabled or expired accounts all map to
     * {@link CoreError#INVALID_CREDENTIALS}, so a response says nothing about an account.
     * Unmapped exceptions return null so the resolver can honor Spring's HTTP status.
     */
    static WebError find(Throwable ex) {
        return ex == null ? null : BY_TYPE.get(ex.getClass());
    }

    private static final ClassValue<WebError> BY_TYPE = new ClassValue<>() {
        @Override
        protected WebError computeValue(Class<?> type) {
            var security = false;
            for (Class<?> c = type; c != null && c != Throwable.class; c = c.getSuperclass()) {
                var error = byClassName(c.getName());
                if (error != null) {
                    return error;
                }
                security |= c.getName().startsWith(SPRING_SECURITY);
            }
            return security ? CoreError.INTERNAL_ERROR : null;
        }
    };

    /** The mapping by exact class name; {@code null} if the class is not mapped. */
    private static WebError byClassName(String name) {
        return switch (name) {
            // Spring Security: credentials
            case "org.springframework.security.authentication.BadCredentialsException",
                 "org.springframework.security.core.userdetails.UsernameNotFoundException",
                 "org.springframework.security.authentication.AuthenticationCredentialsNotFoundException",
                 "org.springframework.security.web.authentication.preauth.PreAuthenticatedCredentialsNotFoundException",
                 "org.springframework.security.ldap.authentication.ad.ActiveDirectoryAuthenticationException",
                 "org.springframework.security.web.server.authentication.SwitchUserWebFilter$SwitchUserAuthenticationException"
                    -> CoreError.INVALID_CREDENTIALS;
            case "org.springframework.security.authentication.InsufficientAuthenticationException" -> CoreError.AUTHENTICATION_REQUIRED;
            case "org.springframework.security.authentication.LockedException" -> CoreError.INVALID_CREDENTIALS;
            case "org.springframework.security.authentication.DisabledException" -> CoreError.INVALID_CREDENTIALS;
            case "org.springframework.security.authentication.AccountExpiredException" -> CoreError.INVALID_CREDENTIALS;
            case "org.springframework.security.authentication.CredentialsExpiredException" -> CREDENTIALS_EXPIRED;
            case "org.springframework.security.authentication.password.CompromisedPasswordException" -> COMPROMISED_PASSWORD;

            // Spring Security: authorization
            case "org.springframework.security.access.AccessDeniedException",
                 "org.springframework.security.authorization.AuthorizationDeniedException"
                    -> CoreError.ACCESS_DENIED;

            // Spring Security: tokens
            case "org.springframework.security.oauth2.jwt.JwtException",
                 "org.springframework.security.oauth2.jwt.BadJwtException",
                 "org.springframework.security.oauth2.jwt.JwtValidationException",
                 "org.springframework.security.oauth2.server.resource.InvalidBearerTokenException",
                 "org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException",
                 "org.springframework.security.authentication.ott.InvalidOneTimeTokenException",
                 "org.springframework.security.web.authentication.www.NonceExpiredException"
                    -> CoreError.TOKEN_EXPIRED;

            // Spring Security: OAuth2
            case "org.springframework.security.oauth2.core.OAuth2AuthenticationException",
                 "org.springframework.security.oauth2.core.OAuth2AuthorizationException",
                 "org.springframework.security.oauth2.client.ClientAuthorizationException",
                 "org.springframework.security.oauth2.client.ClientAuthorizationRequiredException",
                 "org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter$OAuth2AuthorizationRequestException",
                 "org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionException"
                    -> CoreError.AUTHENTICATION_REQUIRED;
            case "org.springframework.security.oauth2.client.web.InvalidClientRegistrationIdException",
                 "org.springframework.security.oauth2.jwt.JwtDecoderInitializationException",
                 "org.springframework.security.oauth2.jwt.JwtEncodingException"
                    -> CoreError.CONFIGURATION_ERROR;

            // Spring Security: CSRF
            case "org.springframework.security.web.csrf.CsrfException",
                 "org.springframework.security.web.csrf.InvalidCsrfTokenException",
                 "org.springframework.security.web.csrf.MissingCsrfTokenException",
                 "org.springframework.security.web.server.csrf.CsrfException"
                    -> CSRF_ERROR;

            // Spring Security: session and remember-me cookie
            case "org.springframework.security.web.authentication.rememberme.CookieTheftException",
                 "org.springframework.security.web.authentication.rememberme.InvalidCookieException",
                 "org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException",
                 "org.springframework.security.web.authentication.session.SessionAuthenticationException"
                    -> CoreError.AUTHENTICATION_REQUIRED;

            // Spring Security: request
            case "org.springframework.security.web.firewall.RequestRejectedException",
                 "org.springframework.security.web.server.firewall.ServerExchangeRejectedException"
                    -> BAD_REQUEST;
            case "org.springframework.security.ldap.ppolicy.PasswordPolicyException" -> PASSWORD_POLICY;

            // Spring Security: ACL resources
            case "org.springframework.security.acls.model.NotFoundException" -> CoreError.RESOURCE_NOT_FOUND;
            case "org.springframework.security.acls.model.AlreadyExistsException" -> CoreError.RESOURCE_ALREADY_EXISTS;
            case "org.springframework.security.acls.model.ChildrenExistException" -> CoreError.RESOURCE_CONFLICT;

            // Spring Security: internal
            case "org.springframework.security.authentication.AuthenticationServiceException",
                 "org.springframework.security.authentication.InternalAuthenticationServiceException",
                 "org.springframework.security.authentication.ProviderNotFoundException",
                 "org.springframework.security.access.AuthorizationServiceException",
                 "org.springframework.security.access.hierarchicalroles.CycleInRoleHierarchyException",
                 "org.springframework.security.acls.model.UnloadedSidException",
                 "org.springframework.security.acls.domain.IdentityUnavailableException",
                 "org.springframework.security.web.UnreachableFilterChainException"
                    -> CoreError.INTERNAL_ERROR;

            // Spring MVC and validation
            case "org.springframework.web.servlet.NoHandlerFoundException",
                 "org.springframework.web.servlet.resource.NoResourceFoundException"
                    -> ENDPOINT_NOT_FOUND;
            case "org.springframework.web.HttpRequestMethodNotSupportedException" -> METHOD_NOT_ALLOWED;
            case "org.springframework.web.HttpMediaTypeNotAcceptableException" -> NOT_ACCEPTABLE;
            case "org.springframework.web.HttpMediaTypeNotSupportedException" -> UNSUPPORTED_MEDIA_TYPE;
            case "org.springframework.web.multipart.MaxUploadSizeExceededException" -> PAYLOAD_TOO_LARGE;
            case "org.springframework.http.converter.HttpMessageNotReadableException" -> MESSAGE_NOT_READABLE;
            case "org.springframework.web.bind.MissingServletRequestParameterException" -> MISSING_PARAMETER;
            case "org.springframework.web.method.annotation.MethodArgumentTypeMismatchException" -> TYPE_MISMATCH;
            case "org.springframework.validation.BindException" -> BINDING_ERROR;
            case "org.springframework.web.bind.MethodArgumentNotValidException",
                 "jakarta.validation.ConstraintViolationException"
                    -> CoreError.VALIDATION_FAILED;

            // Persistence
            case "org.springframework.dao.EmptyResultDataAccessException",
                 "org.springframework.orm.jpa.JpaObjectRetrievalFailureException",
                 "jakarta.persistence.EntityNotFoundException"
                    -> CoreError.RESOURCE_NOT_FOUND;
            case "org.springframework.dao.DuplicateKeyException" -> CoreError.RESOURCE_ALREADY_EXISTS;
            case "org.springframework.dao.DataIntegrityViolationException",
                 "org.springframework.dao.OptimisticLockingFailureException",
                 "jakarta.persistence.OptimisticLockException"
                    -> CoreError.RESOURCE_CONFLICT;
            case "org.springframework.dao.TransientDataAccessException",
                 "jakarta.persistence.LockTimeoutException",
                 "jakarta.persistence.QueryTimeoutException",
                 "jakarta.persistence.PessimisticLockException"
                    -> CoreError.DATABASE_UNAVAILABLE;
            case "org.springframework.dao.NonTransientDataAccessException",
                 "org.springframework.transaction.CannotCreateTransactionException",
                 "jakarta.persistence.PersistenceException"
                    -> CoreError.INTERNAL_ERROR;

            // No generic java.lang exceptions (IllegalArgument/IllegalState/UnsupportedOperation/Security):
            // they usually signal internal failures and must stay 500. Client errors are Guard4jExceptions.
            case "java.net.SocketTimeoutException" -> CoreError.EXTERNAL_SERVICE_TIMEOUT;
            case "java.net.ConnectException" -> CoreError.EXTERNAL_SERVICE_UNAVAILABLE;
            case "java.io.IOException" -> CoreError.INTERNAL_ERROR;
            default -> null;
        };
    }

    /**
     * The error for an HTTP status: known statuses use their {@link CoreError} or {@code SpringError}, every other status
     * keeps its value through {@link HttpStatusError}. Used for a status without exception
     * (a plain {@code sendError}) and for Spring exceptions that carry their own status.
     */
    public static WebError forStatus(Integer status) {
        if (status == null) return CoreError.INTERNAL_ERROR;
        return switch (status) {
            case 400 -> BAD_REQUEST;
            case 401 -> CoreError.AUTHENTICATION_REQUIRED;
            case 403 -> CoreError.ACCESS_DENIED;
            case 404 -> ENDPOINT_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 413 -> PAYLOAD_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 429 -> CoreError.RATE_LIMIT_EXCEEDED;
            case 500 -> CoreError.INTERNAL_ERROR;
            case 501 -> NOT_IMPLEMENTED;
            case 502 -> CoreError.EXTERNAL_SERVICE_ERROR;
            case 503 -> SERVICE_UNAVAILABLE;
            case 504 -> CoreError.EXTERNAL_SERVICE_TIMEOUT;
            default  -> new HttpStatusError(status);
        };
    }
}
