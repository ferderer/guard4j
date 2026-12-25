package dev.guard4j.spring.internal.error;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Bean Validation is optional (spring-boot-starter-webmvc does not bring it). Spring introspects
 * every handler and auto-configuration class; without jakarta.validation that must not fail
 * (review 2, finding 1).
 */
class HandlersWithoutValidationTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "dev.guard4j.spring.internal.error.Guard4jExceptionHandler",
        "dev.guard4j.spring.internal.error.Guard4jCatchAllExceptionHandler",
        "dev.guard4j.spring.internal.error.Guard4jErrorController",
        "dev.guard4j.spring.autoconfigure.Guard4jWebAutoConfiguration"
    })
    void classCanBeIntrospectedWithoutBeanValidation(String className) throws Exception {
        try (var loader = classLoaderWithout("validation")) {
            assertThatThrownBy(() -> loader.loadClass("jakarta.validation.ConstraintViolationException"))
                .isInstanceOf(ClassNotFoundException.class);
            assertThat(loader.loadClass(className).getDeclaredMethods()).isNotEmpty();
        }
    }

    private static URLClassLoader classLoaderWithout(String jarNamePart) {
        var classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var urls = Arrays.stream(classPath.split(File.pathSeparator))
            .filter(entry -> !new File(entry).getName().contains(jarNamePart))
            .map(HandlersWithoutValidationTest::toUrl)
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
