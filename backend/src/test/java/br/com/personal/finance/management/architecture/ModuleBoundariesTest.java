package br.com.personal.finance.management.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** Fronteiras de módulo do código de produção (AD-1, AD-2, AD-3, AD-5; AD-8 e AD-11 de segurança). */
class ModuleBoundariesTest {

	static final String ROOT = "br.com.personal.finance.management";

	static final JavaClasses PRODUCTION = new ClassFileImporter()
		.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
		.importPackages(ROOT);

	private final ArchitectureRules rules = new ArchitectureRules(ROOT);

	/** As regras aceitam conjunto vazio: sem isto, um import quebrado passaria em tudo. */
	@Test
	void theProductionClassesAreImported() {
		assertThat(PRODUCTION).extracting(JavaClass::getSimpleName)
			.contains("JobRunner", "IdentityLinkService", "AppUser", "MeController")
			.doesNotContain("ModuleBoundariesTest");
	}

	@Test
	void everyClassIsInAKnownPackage() {
		this.rules.onlyKnownPackages().check(PRODUCTION);
	}

	@Test
	void modulesOnlyFollowTheArrows() {
		this.rules.onlyAllowedArrows().check(PRODUCTION);
	}

	@Test
	void arrowsStartAtApplication() {
		this.rules.arrowsStartAtApplication().check(PRODUCTION);
	}

	@Test
	void modulesOnlyUseTheApiOfEachOther() {
		this.rules.onlyApiAcrossModules().check(PRODUCTION);
	}

	@Test
	void apiPackagesHoldOnlyContracts() {
		this.rules.apiHasOnlyContracts().check(PRODUCTION);
	}

	@Test
	void thereAreNoCyclesBetweenModules() {
		this.rules.noCycles().check(PRODUCTION);
	}

	@Test
	void kernelUsesOnlyTheJdk() {
		this.rules.kernelUsesOnlyTheJdk().check(PRODUCTION);
	}

	@Test
	void kernelAndPlatformImportNoModule() {
		this.rules.crossCuttingDoesNotImportModules().check(PRODUCTION);
	}

	@Test
	void entitiesAndRepositoriesStayWithTheTableOwner() {
		this.rules.entitiesAndRepositoriesBelongToTheTableOwner().check(PRODUCTION);
	}

	@Test
	void thePdfStaysInMemory() {
		this.rules.pdfStaysInMemory().check(PRODUCTION);
	}

	@Test
	void sqlStaysInInsightsAndPersistence() {
		this.rules.sqlOnlyInInsightsAndPersistence().check(PRODUCTION);
	}

	@Test
	void thereAreNoApplicationEvents() {
		this.rules.noApplicationEvents().check(PRODUCTION);
	}

	@Test
	void transactionsAreOpenedOnlyByApplication() {
		this.rules.transactionsOnlyInApplication().check(PRODUCTION);
	}

	@Test
	void everyEndpointDeclaresItsPermission() {
		this.rules.everyEndpointDeclaresItsPermission().check(PRODUCTION);
	}

	@Test
	void springSecurityStaysInTheSecurityModule() {
		this.rules.springSecurityOnlyInTheSecurityModule().check(PRODUCTION);
	}

}
