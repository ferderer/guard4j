package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.api.UserIdSource;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Spring Security is optional (ADR-010). The extractor is loaded in a class loader without
 * the Spring Security jars, as in an application that does not use Spring Security.
 */
class SpringContextExtractorWithoutSecurityTest {

    @Test
    void extractsUserIdWithoutSpringSecurityOnTheClasspath() throws Exception {
        try (var loader = classLoaderWithout("spring-security")) {
            assertThatThrownBy(() -> loader.loadClass("org.springframework.security.core.context.SecurityContextHolder"))
                .isInstanceOf(ClassNotFoundException.class);

            var configType = loader.loadClass("dev.guard4j.spring.autoconfigure.Guard4jProperties$Context");
            var extractorType = loader.loadClass(SpringContextExtractor.class.getName());
            var extractor = extractor(loader, configType, extractorType);

            var mdc = loader.loadClass(MDC.class.getName());
            mdc.getMethod("put", String.class, String.class).invoke(null, "userId", "alice");
            try {
                assertThat(extractorType.getMethod("extractContext").invoke(extractor))
                    .isEqualTo(java.util.Map.of("userId", "alice"));
            } finally {
                mdc.getMethod("clear").invoke(null);
            }
        }
    }

    /** A class loader, unlike a mock, shows that no signature of the extractor needs the servlet API. */
    @Test
    void loadsWithoutAWebStack() throws Exception {
        try (var loader = classLoaderWithout("jakarta.servlet", "spring-web")) {
            var configType = loader.loadClass("dev.guard4j.spring.autoconfigure.Guard4jProperties$Context");
            var extractorType = loader.loadClass(SpringContextExtractor.class.getName());
            var extractor = extractor(loader, configType, extractorType);

            assertThat(extractorType.getDeclaredMethods()).isNotEmpty();
            assertThat(extractorType.getMethod("extractContext").invoke(extractor)).isEqualTo(java.util.Map.of());
        }
    }

    /** With {@code UserIdSource.NONE}, as the auto-configuration does without Spring Security. */
    private static Object extractor(ClassLoader loader, Class<?> configType, Class<?> extractorType) throws Exception {
        var sourceType = loader.loadClass(UserIdSource.class.getName());
        return extractorType.getConstructor(configType, sourceType)
            .newInstance(configType.getConstructor(boolean.class, java.util.List.class).newInstance(true, java.util.List.of()), sourceType.getField("NONE").get(null));
    }

    private static URLClassLoader classLoaderWithout(String... jars) {
        var classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var urls = Arrays.stream(classPath.split(File.pathSeparator))
            .filter(entry -> Arrays.stream(jars).noneMatch(entry::contains))
            .map(SpringContextExtractorWithoutSecurityTest::toUrl)
            .toArray(URL[]::new);
        return new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
    }

    private static URL toUrl(String path) {
        try {
            return new File(path).toURI().toURL();
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(path, e);
        }
    }
}
