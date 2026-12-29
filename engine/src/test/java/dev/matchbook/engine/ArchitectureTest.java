package dev.matchbook.engine;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTest {
    private static final JavaClasses ENGINE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("dev.matchbook.engine");

    @Test
    void engine_uses_no_frameworks() {
        noClasses().should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "org.apache.kafka..", "java.sql..", "javax.sql..",
                        "jakarta..", "org.slf4j..", "com.fasterxml..", "tools.jackson..")
                .check(ENGINE);
    }

    @Test
    void engine_never_reads_the_clock_or_random_sources() {
        noClasses().should().callMethod(System.class, "currentTimeMillis")
                .orShould().callMethod(System.class, "nanoTime")
                .orShould().callMethod(Instant.class, "now")
                .orShould().callMethod(LocalDateTime.class, "now")
                .orShould().callMethod(UUID.class, "randomUUID")
                .orShould().dependOnClassesThat().areAssignableTo(Clock.class)
                .orShould().dependOnClassesThat().areAssignableTo(Random.class)
                .orShould().dependOnClassesThat().areAssignableTo(ThreadLocalRandom.class)
                .because("the engine must be deterministic for replay (ADR 0003)")
                .check(ENGINE);
    }

    @Test
    void engine_keeps_money_in_fixed_point_longs() {
        noClasses().should().dependOnClassesThat().areAssignableTo(java.math.BigDecimal.class)
                .because("prices and money are fixed-point longs (ADR 0004)")
                .check(ENGINE);
    }
}
