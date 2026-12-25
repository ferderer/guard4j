package dev.guard4j.archunit;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import dev.guard4j.Guard4jError;
import dev.guard4j.error.Guard4jException;

import java.util.Set;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.codeUnits;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules for applications that use Guard4j. In a plain JUnit test they need nothing else:
 *
 * <pre>{@code
 * class Guard4jRulesTest {
 *     @Test
 *     void followsTheRulesOfGuard4j() {
 *         var classes = new ClassFileImporter().importPackages("com.example");
 *         Guard4jRules.all().check(classes);
 *         Guard4jRules.noCauseIn("com.example.ki..").check(classes);
 *     }
 * }
 * }</pre>
 *
 * <p>With {@code com.tngtech.archunit:archunit-junit5}, which the application adds itself, they are fields:
 *
 * <pre>{@code
 * @AnalyzeClasses(packages = "com.example")
 * class Guard4jRulesTest {
 *     @ArchTest static final ArchRule guard4j = Guard4jRules.all();
 *     @ArchTest static final ArchRule ki = Guard4jRules.noCauseIn("com.example.ki..");
 * }
 * }</pre>
 *
 * <p>Classes in {@code dev.guard4j} are not checked.
 */
public final class Guard4jRules {

    private static final String GUARD4J = "dev.guard4j..";
    private static final Set<String> MESSAGE_METHODS =
        Set.of("getMessage", "getLocalizedMessage", "getOriginalMessage");

    private Guard4jRules() {
    }

    /**
     * Classes that implement {@link Guard4jError} are enums whose simple name ends with {@code Error}.
     * Interfaces, such as a dimension of the application, and the bodies of enum constants are not
     * checked.
     */
    public static final ArchRule ERRORS_ARE_ENUMS = classes()
        .that().areAssignableTo(Guard4jError.class)
        .and().areNotInterfaces()
        .and(DescribedPredicate.not(enumConstantBodies()))
        .and().resideOutsideOfPackage(GUARD4J)
        .should().beEnums()
        .andShould().haveSimpleNameEndingWith("Error")
        .allowEmptyShould(true);

    /**
     * An exception with a field of a {@link Guard4jError} type extends {@link Guard4jException}: an error
     * is thrown as {@code Guard4jException} or a subclass of it, never carried by another exception.
     */
    public static final ArchRule ONLY_GUARD4J_EXCEPTION = noClasses()
        .that().areAssignableTo(Throwable.class)
        .and().areNotAssignableTo(Guard4jException.class)
        .and().resideOutsideOfPackage(GUARD4J)
        .should(haveFieldOfGuard4jErrorType())
        .allowEmptyShould(true);

    /**
     * No method or constructor that calls {@code Guard4jException.expose} also calls
     * {@code getMessage}, {@code getLocalizedMessage} or {@code getOriginalMessage} on a
     * {@link Throwable}; a lambda counts as part of the method that contains it. A heuristic: it does
     * not follow the value, so it misses a message that reaches {@code expose} through another method,
     * and it also reports a message that the same method uses for something else.
     */
    public static final ArchRule NO_EXCEPTION_MESSAGE_EXPOSED = codeUnits()
        .that().areDeclaredInClassesThat().resideOutsideOfPackage(GUARD4J)
        .should(notCallBoth("expose"))
        .allowEmptyShould(true);

    /** {@link #ERRORS_ARE_ENUMS}, {@link #ONLY_GUARD4J_EXCEPTION} and {@link #NO_EXCEPTION_MESSAGE_EXPOSED}. */
    public static ArchRule all() {
        return CompositeArchRule.of(ERRORS_ARE_ENUMS).and(ONLY_GUARD4J_EXCEPTION).and(NO_EXCEPTION_MESSAGE_EXPOSED);
    }

    /**
     * In these packages no {@code Guard4jException} gets a cause: none is passed to a constructor, and nothing
     * calls {@link Throwable#initCause}, on whatever exception. And no method or constructor (with
     * its lambdas) that calls {@code Guard4jException.log} calls {@code getMessage}, {@code getLocalizedMessage} or
     * {@code getOriginalMessage} on a {@link Throwable}: for code whose exceptions can carry
     * confidential data. Like the other rules on messages a heuristic. Fails if the packages contain no
     * code, so a misspelled package does not pass unnoticed.
     *
     * @param packageIdentifiers ArchUnit package identifiers, such as {@code com.example.ki..}
     */
    public static ArchRule noCauseIn(String... packageIdentifiers) {
        return codeUnits()
            .that().areDeclaredInClassesThat().resideInAnyPackage(packageIdentifiers)
            .should(notPassCause())
            .andShould(notCallInitCause())
            .andShould(notCallBoth("log"));
    }

    private static DescribedPredicate<JavaClass> enumConstantBodies() {
        return DescribedPredicate.describe("enum constant bodies",
            javaClass -> javaClass.getRawSuperclass().map(JavaClass::isEnum).orElse(false));
    }

    private static ArchCondition<JavaClass> haveFieldOfGuard4jErrorType() {
        return new ArchCondition<>("have a field of a type assignable to " + Guard4jError.class.getSimpleName()) {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (var field : javaClass.getFields()) {
                    var satisfied = field.getRawType().isAssignableTo(Guard4jError.class);
                    events.add(new SimpleConditionEvent(field, satisfied, field.getDescription() + " is of type "
                        + field.getRawType().getName()));
                }
            }
        };
    }

    private static ArchCondition<JavaCodeUnit> notCallBoth(String guard4jMethod) {
        return new ArchCondition<>("not call Guard4jException." + guard4jMethod
                + " together with the message of a Throwable") {
            @Override
            public void check(JavaCodeUnit codeUnit, ConditionEvents events) {
                var calls = codeUnit.getMethodCallsFromSelf();
                if (calls.stream().noneMatch(call -> isGuard4jCall(call, guard4jMethod))) {
                    return;
                }
                calls.stream().filter(Guard4jRules::isMessageCall).forEach(call -> events.add(
                    SimpleConditionEvent.violated(call, codeUnit.getDescription() + " calls Guard4jException."
                        + guard4jMethod + " and " + call.getTarget().getDescription() + " "
                        + call.getSourceCodeLocation())));
            }
        };
    }

    private static ArchCondition<JavaCodeUnit> notPassCause() {
        return new ArchCondition<>("not create a Guard4jException with a cause") {
            @Override
            public void check(JavaCodeUnit codeUnit, ConditionEvents events) {
                codeUnit.getConstructorCallsFromSelf().stream()
                    .filter(call -> call.getTargetOwner().isAssignableTo(Guard4jException.class))
                    .filter(call -> call.getTarget().getRawParameterTypes().stream()
                        .anyMatch(type -> type.isAssignableTo(Throwable.class)))
                    .forEach(call -> events.add(SimpleConditionEvent.violated(call, call.getDescription())));
            }
        };
    }

    /** On any exception: the type at the call can be {@code Throwable}, also for a {@code Guard4jException}. */
    private static ArchCondition<JavaCodeUnit> notCallInitCause() {
        return new ArchCondition<>("not call Throwable.initCause") {
            @Override
            public void check(JavaCodeUnit codeUnit, ConditionEvents events) {
                codeUnit.getMethodCallsFromSelf().stream()
                    .filter(call -> call.getName().equals("initCause"))
                    .filter(call -> call.getTargetOwner().isAssignableTo(Throwable.class))
                    .forEach(call -> events.add(SimpleConditionEvent.violated(call, call.getDescription())));
            }
        };
    }

    private static boolean isGuard4jCall(JavaMethodCall call, String name) {
        return call.getName().equals(name) && call.getTargetOwner().isAssignableTo(Guard4jException.class);
    }

    private static boolean isMessageCall(JavaMethodCall call) {
        return MESSAGE_METHODS.contains(call.getName()) && call.getTargetOwner().isAssignableTo(Throwable.class);
    }
}
