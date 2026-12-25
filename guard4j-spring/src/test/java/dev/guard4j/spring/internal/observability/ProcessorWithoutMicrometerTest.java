package dev.guard4j.spring.internal.observability;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Micrometer is optional. The auto-configuration starts and creates the processor in a class
 * loader without any Micrometer jar (review finding 1).
 */
class ProcessorWithoutMicrometerTest {

    @Test
    void autoConfigurationStartsWithoutMicrometer() throws Exception {
        var previous = Thread.currentThread().getContextClassLoader();
        try (var loader = classLoaderWithout("micrometer")) {
            assertThatThrownBy(() -> loader.loadClass("io.micrometer.core.instrument.MeterRegistry"))
                .isInstanceOf(ClassNotFoundException.class);
            Thread.currentThread().setContextClassLoader(loader);

            var contextType = loader.loadClass("org.springframework.context.annotation.AnnotationConfigApplicationContext");
            var config = loader.loadClass("dev.guard4j.spring.autoconfigure.Guard4jAutoConfiguration");
            var context = contextType.getConstructor(Class[].class).newInstance((Object) new Class<?>[] {config});
            try {
                var processorType = loader.loadClass(SpringObservabilityProcessor.class.getName());
                var processor = contextType.getMethod("getBean", Class.class).invoke(context, processorType);
                assertThat(processor).isNotNull();
            } finally {
                contextType.getMethod("close").invoke(context);
            }
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    private static URLClassLoader classLoaderWithout(String jarNamePart) {
        var classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var urls = Arrays.stream(classPath.split(File.pathSeparator))
            .filter(entry -> !new File(entry).getName().contains(jarNamePart))
            .map(ProcessorWithoutMicrometerTest::toUrl)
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
