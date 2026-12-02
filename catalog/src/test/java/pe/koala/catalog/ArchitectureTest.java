package pe.koala.catalog;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.syntax.elements.GivenClassesConjunction;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Component;

/**
 * The hexagonal architecture rules of testing.md 5 (ADR-0002). Each service has its own copy
 * (ADR-0018): a new rule is added to the four services in the same PR.
 *
 * <p>Rules about packages that do not exist yet pass while they are empty ({@code
 * allowEmptyShould}), so they start checking as soon as the first class lands there. Rule 7 only
 * applies to Inventory.
 */
@AnalyzeClasses(packages = "pe.koala.catalog", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "pe.koala.catalog.domain..";
    private static final String APPLICATION = "pe.koala.catalog.application..";
    private static final String APPLICATION_SERVICE = "pe.koala.catalog.application.service..";
    private static final String PORT_OUT = "pe.koala.catalog.application.port.out..";
    private static final String ADAPTER_IN = "pe.koala.catalog.adapter.in..";
    private static final String ADAPTER_OUT = "pe.koala.catalog.adapter.out..";
    private static final String CLOCK_ADAPTER = "pe.koala.catalog.adapter.out.clock..";

    /** 1. The domain depends only on itself and the JDK: no Spring, Reactor, R2DBC, Jackson... */
    @ArchTest
    static final ArchRule domainIsPure =
            classes()
                    .that()
                    .resideInAPackage(DOMAIN)
                    .should()
                    .onlyDependOnClassesThat()
                    .resideInAnyPackage(DOMAIN, "java..")
                    .allowEmptyShould(true);

    /** 2. Application depends only on the domain and Reactor; no adapters, no config. */
    @ArchTest
    static final ArchRule applicationDependsOnlyOnDomainAndReactor =
            classes()
                    .that()
                    .resideInAPackage(APPLICATION)
                    .and()
                    .resideOutsideOfPackage(APPLICATION_SERVICE)
                    .should()
                    .onlyDependOnClassesThat()
                    .resideInAnyPackage(APPLICATION, DOMAIN, "java..", "reactor..")
                    .allowEmptyShould(true);

    /** 2. Same for the services, which may also use {@code @Transactional} (decided 2026-11-15). */
    @ArchTest
    static final ArchRule applicationServicesMayOnlyAddTransactional =
            classes()
                    .that()
                    .resideInAPackage(APPLICATION_SERVICE)
                    .should()
                    .onlyDependOnClassesThat()
                    .resideInAnyPackage(
                            APPLICATION,
                            DOMAIN,
                            "java..",
                            "reactor..",
                            "org.springframework.transaction.annotation..")
                    .allowEmptyShould(true);

    /**
     * 3. An inbound adapter only uses the use cases ({@code application.port.in}). Written as what
     * it must not touch: a positive list would also have to name Spring, Jackson, Reactor...
     */
    @ArchTest
    static final ArchRule inboundAdaptersOnlyUseInputPorts =
            noClasses()
                    .that()
                    .resideInAPackage(ADAPTER_IN)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(APPLICATION_SERVICE, PORT_OUT)
                    .allowEmptyShould(true);

    /** 3. Adapters do not call each other (web, kafka, persistence, clock...). */
    @ArchTest
    static final ArchRule adaptersAreIndependent =
            slices().matching("pe.koala.catalog.adapter.(*).(*)..")
                    .should()
                    .notDependOnEachOther()
                    .allowEmptyShould(true);

    /** 4. Only outbound adapters implement the output ports. */
    @ArchTest
    static final ArchRule onlyOutboundAdaptersImplementOutputPorts =
            classes()
                    .that()
                    .implement(resideInAPackage(PORT_OUT))
                    .should()
                    .resideInAPackage(ADAPTER_OUT)
                    .allowEmptyShould(true);

    /** 5. Domain and application carry no Spring stereotypes: their beans live in config. */
    @ArchTest
    static final ArchRule coreHasNoStereotypes =
            noClasses()
                    .that()
                    .resideInAnyPackage(DOMAIN, APPLICATION)
                    .should()
                    .beMetaAnnotatedWith(Component.class)
                    .allowEmptyShould(true);

    /** 6. Domain and application know nothing about Spring Security or the JWT. */
    @ArchTest
    static final ArchRule coreIgnoresSecurity =
            noClasses()
                    .that()
                    .resideInAnyPackage(DOMAIN, APPLICATION)
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("org.springframework.security..")
                    .allowEmptyShould(true);

    /** 8. Context fields go as key-value pairs, never through the MDC (observability.md 6.1). */
    @ArchTest
    static final ArchRule nobodyUsesTheMdc =
            noClasses().should().dependOnClassesThat().haveFullyQualifiedName("org.slf4j.MDC");

    /** 9. Only the clock adapter reads the system clock; everything else uses the Clock port. */
    @ArchTest
    static final ArchRule onlyTheClockAdapterReadsTheSystemClock =
            outsideTheClockAdapter()
                    .should()
                    .callMethod(Instant.class, "now")
                    .orShould()
                    .callMethod(LocalDate.class, "now")
                    .orShould()
                    .callMethod(LocalDate.class, "now", ZoneId.class)
                    .orShould()
                    .callMethod(LocalDateTime.class, "now")
                    .orShould()
                    .callMethod(LocalDateTime.class, "now", ZoneId.class)
                    .orShould()
                    .callMethod(OffsetDateTime.class, "now")
                    .orShould()
                    .callMethod(OffsetDateTime.class, "now", ZoneId.class)
                    .orShould()
                    .callMethod(ZonedDateTime.class, "now")
                    .orShould()
                    .callMethod(ZonedDateTime.class, "now", ZoneId.class)
                    .orShould()
                    .callMethod(Clock.class, "systemUTC")
                    .orShould()
                    .callMethod(Clock.class, "systemDefaultZone");

    /** 10. Web and Kafka DTOs stay in their adapters. */
    @ArchTest
    static final ArchRule dtosStayInTheirAdapters =
            noClasses()
                    .that()
                    .resideInAnyPackage(DOMAIN, APPLICATION)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "pe.koala.catalog.adapter.in.web..",
                            "pe.koala.catalog.adapter.in.kafka..")
                    .allowEmptyShould(true);

    private static GivenClassesConjunction outsideTheClockAdapter() {
        return noClasses().that().resideOutsideOfPackage(CLOCK_ADAPTER);
    }
}
