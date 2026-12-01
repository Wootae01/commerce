package com.commerce.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;
import static com.tngtech.archunit.library.Architectures.*;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.*;

import java.util.Optional;
import java.util.Set;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * ADR 0003(docs/adr/0003-feature-modules-layered.md)의 의존 규칙을 막는다.
 * 패키지는 com.commerce.{모듈}.{계층}이고, 계층은 presentation / application / domain / infra / config다.
 */
@AnalyzeClasses(packages = "com.commerce", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	private static final String ROOT = "com.commerce.";
	private static final Set<String> OPEN_LAYERS = Set.of("application", "domain");

	// 모듈 안: presentation → application → domain ← infra. config는 조립하는 곳이라 다 볼 수 있다
	@ArchTest
	static final ArchRule layers = layeredArchitecture()
		.consideringOnlyDependenciesInLayers()
		.layer("Presentation").definedBy("com.commerce.*.presentation..")
		.layer("Application").definedBy("com.commerce.*.application..")
		.layer("Domain").definedBy("com.commerce.*.domain..")
		.layer("Infra").definedBy("com.commerce.*.infra..")
		.layer("Config").definedBy("com.commerce.*.config..")
		.whereLayer("Presentation").mayOnlyBeAccessedByLayers("Config")
		.whereLayer("Application").mayOnlyBeAccessedByLayers("Presentation", "Infra", "Config")
		.whereLayer("Domain").mayOnlyBeAccessedByLayers("Presentation", "Application", "Infra", "Config")
		.whereLayer("Infra").mayOnlyBeAccessedByLayers("Config")
		.whereLayer("Config").mayNotBeAccessedByAnyLayer();

	// 다른 모듈은 application·domain까지만 참조한다
	@ArchTest
	static final ArchRule otherModulesOnlyThroughApplicationOrDomain = classes()
		.that().resideInAPackage("com.commerce.*..")
		.should(new ArchCondition<JavaClass>("다른 모듈은 application·domain까지만 참조한다") {
			@Override
			public void check(JavaClass source, ConditionEvents events) {
				Optional<String> sourceModule = moduleOf(source);
				for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
					JavaClass target = dependency.getTargetClass();
					Optional<String> targetModule = moduleOf(target);
					if (sourceModule.isEmpty() || targetModule.isEmpty() || sourceModule.equals(targetModule)) {
						continue;
					}
					String targetLayer = layerOf(target).orElse("");
					if (!OPEN_LAYERS.contains(targetLayer) && !isSharedApiResponse(source, target)) {
						events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
					}
				}
			}
		});

	// 모듈 사이 순환 금지
	@ArchTest
	static final ArchRule noModuleCycles = slices()
		.matching("com.commerce.(*)..")
		.should().beFreeOfCycles();

	// 업무 로직(application·domain)과 presentation은 저장·외부 연동 기술을 모른다. 구현은 infra에 둔다
	@ArchTest
	static final ArchRule noInfraTechOutsideInfra = noClasses()
		.that().resideInAnyPackage("com.commerce.*.application..", "com.commerce.*.domain..",
			"com.commerce.*.presentation..")
		.should().dependOnClassesThat().resideInAnyPackage(
			"org.springframework.data.jpa.repository..",
			"org.springframework.data.repository..",
			"org.springframework.jdbc..",
			"org.springframework.data.redis..",
			"org.springframework.web.client..",
			"org.springframework.http.client..")
		.orShould().dependOnClassesThat().haveFullyQualifiedName("jakarta.persistence.EntityManager");

	// 예외: 공통 API 응답 형식(GeneralResponse·ErrorResponse·PageResponse)은 global.presentation에 있고 모든 presentation이 쓴다
	private static boolean isSharedApiResponse(JavaClass source, JavaClass target) {
		return layerOf(source).filter("presentation"::equals).isPresent()
			&& moduleOf(target).filter("global"::equals).isPresent()
			&& layerOf(target).filter("presentation"::equals).isPresent();
	}

	private static Optional<String> moduleOf(JavaClass javaClass) {
		return segment(javaClass, 0);
	}

	private static Optional<String> layerOf(JavaClass javaClass) {
		return segment(javaClass, 1);
	}

	// com.commerce.{0}.{1}...
	private static Optional<String> segment(JavaClass javaClass, int index) {
		String packageName = javaClass.getPackageName();
		if (!packageName.startsWith(ROOT)) {
			return Optional.empty();
		}
		String[] parts = packageName.substring(ROOT.length()).split("\\.");
		return parts.length > index ? Optional.of(parts[index]) : Optional.empty();
	}
}
