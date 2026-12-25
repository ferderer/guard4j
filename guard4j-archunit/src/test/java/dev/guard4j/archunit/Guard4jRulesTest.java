package dev.guard4j.archunit;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Guard4jRulesTest {

    private static JavaClasses fixture(String name) {
        return new ClassFileImporter().importPackages("fixtures." + name);
    }

    private static EvaluationResult check(ArchRule rule, String fixture) {
        return rule.evaluate(fixture(fixture));
    }

    private static String violations(ArchRule rule, String fixture) {
        var result = check(rule, fixture);
        assertThat(result.hasViolation()).as("violated").isTrue();
        return String.join("\n", result.getFailureReport().getDetails());
    }

    @Test
    void errorsAreEnumsNamedError() {
        assertThat(check(Guard4jRules.ERRORS_ARE_ENUMS, "errors.ok").hasViolation()).isFalse();
        assertThat(violations(Guard4jRules.ERRORS_ARE_ENUMS, "errors.bad"))
            .contains("fixtures.errors.bad.OrderErrors")
            .contains("fixtures.errors.bad.ParseError");
    }

    @Test
    void onlyGuard4jExceptionAndItsSubclassesCarryAnError() {
        assertThat(check(Guard4jRules.ONLY_GUARD4J_EXCEPTION, "exceptions.ok").hasViolation()).isFalse();
        assertThat(violations(Guard4jRules.ONLY_GUARD4J_EXCEPTION, "exceptions.bad"))
            .contains("fixtures.exceptions.bad.OrderException.error");
    }

    @Test
    void noExceptionMessageIsExposed() {
        assertThat(check(Guard4jRules.NO_EXCEPTION_MESSAGE_EXPOSED, "messages.ok").hasViolation()).isFalse();
        assertThat(violations(Guard4jRules.NO_EXCEPTION_MESSAGE_EXPOSED, "messages.bad"))
            .contains("Importer.parse(java.lang.String)> calls Guard4jException.expose"
                + " and method <fixtures.messages.bad.ParseException.getOriginalMessage()>")
            // the call in the lambda counts for the method that contains it
            .contains("Importer.find(java.util.Optional, java.lang.String)> calls Guard4jException.expose"
                + " and method <fixtures.messages.bad.ParseException.getMessage()>");
    }

    @Test
    void allCombinesTheThreeRules() {
        assertThat(Guard4jRules.all().evaluate(new ClassFileImporter().importPackages(
            "fixtures.errors.ok", "fixtures.exceptions.ok", "fixtures.messages.ok")).hasViolation()).isFalse();
        assertThat(violations(Guard4jRules.all(), "errors.bad")).contains("OrderErrors");
        assertThat(violations(Guard4jRules.all(), "exceptions.bad")).contains("OrderException");
        assertThat(violations(Guard4jRules.all(), "messages.bad")).contains("getOriginalMessage");
    }

    @Test
    void allPassesAnApplicationWithoutErrorsOrExceptions() {
        assertThat(Guard4jRules.all().evaluate(fixture("cause.ok")).hasViolation()).isFalse();
    }

    @Test
    void noCauseInThePackage() {
        assertThat(check(Guard4jRules.noCauseIn("fixtures.cause.ok.."), "cause.ok").hasViolation()).isFalse();
        assertThat(violations(Guard4jRules.noCauseIn("fixtures.cause.bad.."), "cause.bad"))
            .contains("Assistant.answer")
            .contains("Assistant.summarize")
            .contains("getMessage")
            .containsPattern("Assistant\\.translate.* calls method <.*\\.initCause\\(java\\.lang\\.Throwable\\)>");
    }

    @Test
    void noCauseInLeavesOtherPackagesAlone() {
        assertThat(Guard4jRules.noCauseIn("fixtures.cause.ok..").evaluate(
            new ClassFileImporter().importPackages("fixtures.cause")).hasViolation()).isFalse();
    }
}
