package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.CoreError;
import dev.guard4j.error.WebError;
import dev.guard4j.spring.api.ErrorResolver;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * Default {@link ErrorResolver}: failed input validation and the explicit mapping by class name first;
 * otherwise the status Spring gives the exception ({@link ErrorResponse}, e.g.
 * {@code ResponseStatusException}, or {@link ResponseStatus @ResponseStatus}) through
 * {@link #forStatus(int)}; otherwise {@link CoreError#INTERNAL_ERROR}.
 */
public class SpringErrorResolver implements ErrorResolver {

    @Override
    public WebError resolve(Throwable ex) {
        if (ValidationErrors.isConstraintViolation(ex)) {
            return ConstraintViolations.isInput(ex) ? CoreError.VALIDATION_FAILED : CoreError.INTERNAL_ERROR;
        }
        // Spring's own status is 400 for parameters; for a return value it is 500, which stays.
        if (ex instanceof HandlerMethodValidationException method && !method.isForReturnValue()) {
            return CoreError.VALIDATION_FAILED;
        }
        var mapped = find(ex);
        if (mapped == CoreError.INVALID_CREDENTIALS && isExpiredJwt(ex)) {
            return CoreError.TOKEN_EXPIRED;
        }
        if (mapped != null) {
            return mapped;
        }
        var status = springStatus(ex);
        if (status == null) {
            return CoreError.INTERNAL_ERROR;
        }
        return forStatus(status);
    }

    private static Integer springStatus(Throwable ex) {
        if (ex instanceof ErrorResponse response) {
            return response.getStatusCode().value();
        }
        if (ex == null) {
            return null;
        }
        var annotation = AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
        return annotation != null ? annotation.code().value() : null;
    }

    /** The exception of the decoder, or the one a bearer token filter throws with it as the cause. */
    private static boolean isExpiredJwt(Throwable ex) {
        return isExpired(ex) || isExpired(ex.getCause());
    }

    private static boolean isExpired(Throwable ex) {
        return ex != null && ex.getClass().getName().equals(JWT_VALIDATION) && JwtExpiry.isOnlyExpired(ex);
    }

    private static final String JWT_VALIDATION = "org.springframework.security.oauth2.jwt.JwtValidationException";

    private static final String SPRING_SECURITY = "org.springframework.security.";

    /**
     * Map an exception to a {@link CoreError} or {@link SpringError} by its class and its superclasses.
     *
     * <p>The class names are matched exactly by {@link #byClassName(String)}, first for the
     * exception's own class, then for each superclass, so the most specific mapping wins
     * and an application subclass of a mapped exception maps like its parent. The result is
     * cached per exception class.
     *
     * <p>A class is listed only if neither a superclass nor the fallback gives the same error: an
     * exception of Spring Security that is not listed is an {@link CoreError#INTERNAL_ERROR}, one of
     * Spring MVC gets the error for its status. So every concrete exception class of Spring Security
     * has a grouped value (ADR-011). The mapping uses class names, so none of its modules has to
     * be on the classpath.
     * Unknown users, wrong passwords and locked, disabled or expired accounts all map to
     * {@link CoreError#INVALID_CREDENTIALS}, so a response says nothing about an account.
     * So do tokens that are not accepted; only {@link #resolve} tells an expired JWT apart.
     * Null means unmapped, so the resolver can honor Spring's HTTP status.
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
            case "org.springframework.security.authentication.CredentialsExpiredException" -> SpringError.CREDENTIALS_EXPIRED;
            case "org.springframework.security.authentication.password.CompromisedPasswordException" -> SpringError.COMPROMISED_PASSWORD;

            // Spring Security: authorization
            case "org.springframework.security.access.AccessDeniedException" -> CoreError.ACCESS_DENIED;
            // Its parent is AccessDeniedException, but it means that the decision could not be made.
            case "org.springframework.security.access.AuthorizationServiceException" -> CoreError.INTERNAL_ERROR;

            // Spring Security: tokens. An expired JWT is told apart in resolve(), by its validation errors.
            case "org.springframework.security.oauth2.jwt.JwtException",
                 "org.springframework.security.oauth2.server.resource.InvalidBearerTokenException",
                 "org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException",
                 "org.springframework.security.authentication.ott.InvalidOneTimeTokenException",
                 "org.springframework.security.web.authentication.www.NonceExpiredException"
                    -> CoreError.INVALID_CREDENTIALS;

            // Spring Security: OAuth2
            case "org.springframework.security.oauth2.core.OAuth2AuthenticationException",
                 "org.springframework.security.oauth2.core.OAuth2AuthorizationException",
                 "org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter$OAuth2AuthorizationRequestException",
                 "org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionException"
                    -> CoreError.AUTHENTICATION_REQUIRED;
            case "org.springframework.security.oauth2.client.web.InvalidClientRegistrationIdException",
                 "org.springframework.security.oauth2.jwt.JwtDecoderInitializationException",
                 "org.springframework.security.oauth2.jwt.JwtEncodingException"
                    -> CoreError.CONFIGURATION_ERROR;

            // Spring Security: CSRF
            case "org.springframework.security.web.csrf.CsrfException",
                 "org.springframework.security.web.server.csrf.CsrfException"
                    -> SpringError.CSRF_ERROR;

            // Spring Security: session and remember-me cookie
            case "org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException",
                 "org.springframework.security.web.authentication.session.SessionAuthenticationException"
                    -> CoreError.AUTHENTICATION_REQUIRED;

            // Spring Security: request
            case "org.springframework.security.web.firewall.RequestRejectedException",
                 "org.springframework.security.web.server.firewall.ServerExchangeRejectedException"
                    -> SpringError.BAD_REQUEST;
            case "org.springframework.security.ldap.ppolicy.PasswordPolicyException" -> SpringError.PASSWORD_POLICY;

            // Spring Security: ACL resources
            case "org.springframework.security.acls.model.NotFoundException" -> CoreError.RESOURCE_NOT_FOUND;
            case "org.springframework.security.acls.model.AlreadyExistsException" -> CoreError.RESOURCE_ALREADY_EXISTS;
            case "org.springframework.security.acls.model.ChildrenExistException" -> CoreError.RESOURCE_CONFLICT;

            // Spring MVC and validation
            case "org.springframework.web.servlet.NoHandlerFoundException",
                 "org.springframework.web.servlet.resource.NoResourceFoundException"
                    -> SpringError.ENDPOINT_NOT_FOUND;
            case "org.springframework.http.converter.HttpMessageNotReadableException" -> SpringError.MESSAGE_NOT_READABLE;
            case "org.springframework.web.bind.MissingServletRequestParameterException" -> SpringError.MISSING_PARAMETER;
            case "org.springframework.web.method.annotation.MethodArgumentTypeMismatchException" -> SpringError.TYPE_MISMATCH;
            case "org.springframework.validation.BindException" -> SpringError.BINDING_ERROR;
            case "org.springframework.web.bind.MethodArgumentNotValidException" -> CoreError.VALIDATION_FAILED;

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

            // No generic exceptions (IllegalArgument, IllegalState, IOException, PersistenceException, …): unmapped
            // they are 500, and a subclass with a status of its own keeps it (ADR-007).
            case "java.net.SocketTimeoutException" -> CoreError.EXTERNAL_SERVICE_TIMEOUT;
            case "java.net.ConnectException" -> CoreError.EXTERNAL_SERVICE_UNAVAILABLE;
            default -> null;
        };
    }

    /**
     * The error for an HTTP status: the {@link CoreError} if exactly one has the general meaning of the status, else
     * the {@link SpringError} for the status itself, else {@link HttpStatusError}, which keeps the value (table in
     * ADR-005). 422 stays {@code HTTP_422}: three values share it, none is general. Used for a status without exception
     * (a plain {@code sendError}) and for Spring exceptions that carry their own status.
     */
    static WebError forStatus(int status) {
        return switch (status) {
            case 400 -> SpringError.BAD_REQUEST;
            case 401 -> CoreError.AUTHENTICATION_REQUIRED;
            case 403 -> CoreError.ACCESS_DENIED;
            case 404 -> CoreError.RESOURCE_NOT_FOUND;
            case 405 -> SpringError.METHOD_NOT_ALLOWED;
            case 406 -> SpringError.NOT_ACCEPTABLE;
            case 409 -> CoreError.RESOURCE_CONFLICT;
            case 410 -> CoreError.RESOURCE_GONE;
            case 413 -> SpringError.PAYLOAD_TOO_LARGE;
            case 415 -> SpringError.UNSUPPORTED_MEDIA_TYPE;
            case 429 -> CoreError.RATE_LIMIT_EXCEEDED;
            case 500 -> CoreError.INTERNAL_ERROR;
            case 501 -> SpringError.NOT_IMPLEMENTED;
            case 502 -> CoreError.EXTERNAL_SERVICE_ERROR;
            case 503 -> SpringError.SERVICE_UNAVAILABLE;
            case 504 -> CoreError.EXTERNAL_SERVICE_TIMEOUT;
            default  -> new HttpStatusError(status);
        };
    }
}
