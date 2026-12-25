package dev.guard4j.spring.internal.error;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.objenesis.SpringObjenesis;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a client gets for each exception Guard4j knows: name, status and whether a retry makes sense
 * (ADR-005, ADR-011). It asks the resolver, so it does not matter whether the mapping names the class,
 * one of its superclasses, or leaves it to the status Spring gives it.
 */
class ExceptionMappingTest {

    private static final String SECURITY = "org.springframework.security.";

    private record Answer(String name, int status, boolean retryable) {}

    private final Map<String, Answer> expected = new LinkedHashMap<>();

    /** Exceptions whose answer depends on their state; the others are created without a constructor. */
    private final Map<String, Throwable> instances = new LinkedHashMap<>();

    private void expect(String name, int status, boolean retryable, String... classNames) {
        for (var className : classNames) {
            assertThat(expected.put(className, new Answer(name, status, retryable))).as(className + " is listed once").isNull();
        }
    }

    private void expect(String name, int status, boolean retryable, Throwable instance) {
        expect(name, status, retryable, instance.getClass().getName());
        instances.put(instance.getClass().getName(), instance);
    }

    private void springSecurity() {
        expect("INVALID_CREDENTIALS", 401, false,
            SECURITY + "authentication.BadCredentialsException",
            SECURITY + "core.userdetails.UsernameNotFoundException",
            SECURITY + "authentication.AuthenticationCredentialsNotFoundException",
            SECURITY + "web.authentication.preauth.PreAuthenticatedCredentialsNotFoundException",
            SECURITY + "ldap.authentication.ad.ActiveDirectoryAuthenticationException",
            SECURITY + "web.server.authentication.SwitchUserWebFilter$SwitchUserAuthenticationException",
            SECURITY + "authentication.LockedException",
            SECURITY + "authentication.DisabledException",
            SECURITY + "authentication.AccountExpiredException",
            SECURITY + "oauth2.jwt.JwtException",
            SECURITY + "oauth2.jwt.BadJwtException",
            SECURITY + "oauth2.server.resource.InvalidBearerTokenException",
            SECURITY + "oauth2.server.resource.introspection.BadOpaqueTokenException",
            SECURITY + "authentication.ott.InvalidOneTimeTokenException",
            SECURITY + "web.authentication.www.NonceExpiredException");
        expect("INVALID_CREDENTIALS", 401, false,   // an expired one: JwtErrorTest
            new JwtValidationException("x", List.of(new OAuth2Error("invalid_token"))));
        expect("AUTHENTICATION_REQUIRED", 401, false,
            SECURITY + "authentication.InsufficientAuthenticationException",
            SECURITY + "oauth2.core.OAuth2AuthenticationException",
            SECURITY + "oauth2.core.OAuth2AuthorizationException",
            SECURITY + "oauth2.client.ClientAuthorizationException",
            SECURITY + "oauth2.client.ClientAuthorizationRequiredException",
            SECURITY + "oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter$OAuth2AuthorizationRequestException",
            SECURITY + "oauth2.server.resource.introspection.OAuth2IntrospectionException",
            SECURITY + "web.authentication.rememberme.CookieTheftException",
            SECURITY + "web.authentication.rememberme.InvalidCookieException",
            SECURITY + "web.authentication.rememberme.RememberMeAuthenticationException",
            SECURITY + "web.authentication.session.SessionAuthenticationException");
        expect("CREDENTIALS_EXPIRED", 401, false, SECURITY + "authentication.CredentialsExpiredException");
        expect("COMPROMISED_PASSWORD", 401, false, SECURITY + "authentication.password.CompromisedPasswordException");
        expect("ACCESS_DENIED", 403, false,
            SECURITY + "access.AccessDeniedException",
            SECURITY + "authorization.AuthorizationDeniedException");
        expect("CSRF_ERROR", 403, false,
            SECURITY + "web.csrf.CsrfException",
            SECURITY + "web.csrf.InvalidCsrfTokenException",
            SECURITY + "web.csrf.MissingCsrfTokenException",
            SECURITY + "web.server.csrf.CsrfException");
        expect("BAD_REQUEST", 400, false,
            SECURITY + "web.firewall.RequestRejectedException",
            SECURITY + "web.server.firewall.ServerExchangeRejectedException");
        expect("PASSWORD_POLICY", 400, false, SECURITY + "ldap.ppolicy.PasswordPolicyException");
        expect("RESOURCE_NOT_FOUND", 404, false, SECURITY + "acls.model.NotFoundException");
        expect("RESOURCE_ALREADY_EXISTS", 409, false, SECURITY + "acls.model.AlreadyExistsException");
        expect("RESOURCE_CONFLICT", 409, false, SECURITY + "acls.model.ChildrenExistException");
        expect("CONFIGURATION_ERROR", 500, false,
            SECURITY + "oauth2.client.web.InvalidClientRegistrationIdException",
            SECURITY + "oauth2.jwt.JwtDecoderInitializationException",
            SECURITY + "oauth2.jwt.JwtEncodingException");
        expect("INTERNAL_ERROR", 500, false,
            SECURITY + "authentication.AuthenticationServiceException",
            SECURITY + "authentication.InternalAuthenticationServiceException",
            SECURITY + "authentication.ProviderNotFoundException",
            SECURITY + "access.AuthorizationServiceException",
            SECURITY + "access.hierarchicalroles.CycleInRoleHierarchyException",
            SECURITY + "acls.model.UnloadedSidException",
            SECURITY + "acls.domain.IdentityUnavailableException",
            SECURITY + "web.UnreachableFilterChainException");
    }

    private void springMvcAndPersistence() {
        expect("ENDPOINT_NOT_FOUND", 404, false, new NoHandlerFoundException("GET", "/x", new HttpHeaders()));
        expect("ENDPOINT_NOT_FOUND", 404, false, new NoResourceFoundException(HttpMethod.GET, "/x", "x"));
        expect("METHOD_NOT_ALLOWED", 405, false, new HttpRequestMethodNotSupportedException("PUT", Set.of("GET")));
        expect("NOT_ACCEPTABLE", 406, false, new HttpMediaTypeNotAcceptableException("x"));
        expect("UNSUPPORTED_MEDIA_TYPE", 415, false, new HttpMediaTypeNotSupportedException("x"));
        expect("PAYLOAD_TOO_LARGE", 413, false, new MaxUploadSizeExceededException(1));
        expect("MISSING_PARAMETER", 400, false, new MissingServletRequestParameterException("q", "String"));
        expect("MESSAGE_NOT_READABLE", 400, false, "org.springframework.http.converter.HttpMessageNotReadableException");
        expect("TYPE_MISMATCH", 400, false, "org.springframework.web.method.annotation.MethodArgumentTypeMismatchException");
        expect("BINDING_ERROR", 400, false, "org.springframework.validation.BindException");
        expect("VALIDATION_FAILED", 422, false, "org.springframework.web.bind.MethodArgumentNotValidException");
        expect("INTERNAL_ERROR", 500, false,        // with a parameter: ValidationResponseTest
            "jakarta.validation.ConstraintViolationException");
        expect("RESOURCE_NOT_FOUND", 404, false,
            "org.springframework.dao.EmptyResultDataAccessException",
            "org.springframework.orm.jpa.JpaObjectRetrievalFailureException",
            "jakarta.persistence.EntityNotFoundException");
        expect("RESOURCE_ALREADY_EXISTS", 409, false, "org.springframework.dao.DuplicateKeyException");
        expect("RESOURCE_CONFLICT", 409, false,
            "org.springframework.dao.DataIntegrityViolationException",
            "org.springframework.dao.OptimisticLockingFailureException",
            "jakarta.persistence.OptimisticLockException");
        expect("DATABASE_UNAVAILABLE", 503, true, new TransientDataAccessResourceException("x"));   // its parent is abstract
        expect("DATABASE_UNAVAILABLE", 503, true,
            "jakarta.persistence.LockTimeoutException",
            "jakarta.persistence.QueryTimeoutException",
            "jakarta.persistence.PessimisticLockException");
        expect("EXTERNAL_SERVICE_TIMEOUT", 504, true, "java.net.SocketTimeoutException");
        expect("EXTERNAL_SERVICE_UNAVAILABLE", 503, true, "java.net.ConnectException");
    }

    private Throwable instanceOf(String className) throws ClassNotFoundException {
        var instance = instances.get(className);
        return instance != null ? instance
            : (Throwable) new SpringObjenesis().newInstance(Class.forName(className, false, getClass().getClassLoader()));
    }

    @Test
    void everyKnownExceptionHasItsAnswer() throws ClassNotFoundException {
        springSecurity();
        springMvcAndPersistence();

        var resolver = new SpringErrorResolver();
        var softly = new SoftAssertions();
        for (var entry : expected.entrySet()) {
            var error = resolver.resolve(instanceOf(entry.getKey()));
            var retryable = (boolean) ErrorDimensions.of(error).get("retryable");
            softly.assertThat(new Answer(error.name(), error.httpStatus().value(), retryable))
                .as(entry.getKey()).isEqualTo(entry.getValue());
        }
        softly.assertAll();
    }

    /** A new exception after an update of Spring Security needs a decision, so it has to be listed above. */
    @Test
    void everyAuthenticationAndAccessDeniedExceptionOfSpringSecurityIsListed() {
        springSecurity();
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return definition.getMetadata().isConcrete();   // nested classes too
            }
        };
        scanner.addIncludeFilter(new AssignableTypeFilter(AuthenticationException.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(AccessDeniedException.class));

        var found = scanner.findCandidateComponents("org.springframework.security").stream()
            .map(BeanDefinition::getBeanClassName).toList();

        assertThat(found).contains(SECURITY + "authentication.BadCredentialsException");
        assertThat(expected.keySet()).containsAll(found);
    }
}
