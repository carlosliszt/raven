/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Keeps the layers from using what they should not.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@AnalyzeClasses(packagesOf = RavenApplication.class, importOptions = DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainUsesOnlyJava = classes().that().resideInAPackage("..raven.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("..raven.domain..", "java..", "javax.crypto..");

    @ArchTest
    static final ArchRule applicationUsesOnlyTheDomain = classes().that().resideInAPackage("..raven.application..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("..raven.application..", "..raven.domain..", "java..");

    @ArchTest
    static final ArchRule portsDoNotKnowServices = noClasses().that().resideInAPackage("..application.port..")
            .should().dependOnClassesThat().resideInAPackage("..application.service..");

    @ArchTest
    static final ArchRule outgoingPortsDoNotKnowIncomingOnes = noClasses()
            .that().resideInAPackage("..application.port.out..")
            .should().dependOnClassesThat().resideInAPackage("..application.port.in..");

    @ArchTest
    static final ArchRule adaptersUseOnlyPorts = noClasses().that().resideInAPackage("..raven.adapter..")
            .should().dependOnClassesThat().resideInAPackage("..application.service..");

    @ArchTest
    static final ArchRule adaptersDoNotKnowEachOther = slices().matching("..raven.adapter.(*.*)..")
            .should().notDependOnEachOther();
}
