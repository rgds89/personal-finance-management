package br.com.personal.finance.management.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Cada regra tem um fixture que a viola, e ela precisa falhar citando todas as classes violadoras. O fixture
 * {@code compliant} é o outro lado: código correto que nenhuma regra pode recusar.
 */
class ArchitectureRulesViolationTest {

	private static final String FIXTURES = "br.com.personal.finance.archfixtures.";

	static Stream<Arguments> violations() {
		return Stream.of(
				violation("unknownpackage", ArchitectureRules::onlyKnownPackages, "Stray", "LooseInRoot", "RogueApplication"),
				violation("arrows", ArchitectureRules::onlyAllowedArrows, "ArrowBreaker"),
				violation("origin", ArchitectureRules::arrowsStartAtApplication, "PageUsingModule", "EntryUsingModule",
						"ContractUsingModule", "StoreUsingModule", "ImportPageUsingModule"),
				violation("internals", ArchitectureRules::onlyApiAcrossModules, "InternalPeeker", "PlatformPeeker"),
				violation("apicontent", ArchitectureRules::apiHasOnlyContracts, "ConcreteService", "WebContract",
						"JpaContract", "RepositoryContract", "ServletContract", "UploadContract"),
				violation("cycle", ArchitectureRules::noCycles, "LedgerSide", "PlanningSide"),
				violation("kernelspring", ArchitectureRules::kernelUsesOnlyTheJdk, "SpringInKernel"),
				violation("crosscutting", ArchitectureRules::crossCuttingDoesNotImportModules, "PlatformUsingModule",
						"KernelUsingModule"),
				violation("ownership", ArchitectureRules::entitiesAndRepositoriesBelongToTheTableOwner, "ForeignEntry",
						"Untabled", "ForeignRepository", "EntryView", "EntryController", "EntryInWeb"),
				violation("sql", ArchitectureRules::sqlOnlyInInsightsAndPersistence, "JdbcInApplication",
						"NativeRepository", "NativeThroughEntityManager",
						"NamedNativeEntry", "DataSourceInApplication", "RawConnection", "NativeAnnotationRepository",
						"StoredProcedureCall", "PlatformJdbc", "KernelJdbc", "RawStatement", "RawPreparedStatement", "DriverLookup", "NativeMutation",
						"NamedNativeEntries", "HibernateNativeEntry", "HibernateNativeEntries"),
				violation("pdfdisk", ArchitectureRules::pdfStaysInMemory, "LoadsFromFile", "ReadsBufferedFile",
						"TempFileOnly", "MixedMemory", "TempFileCache"),
				violation("events", ArchitectureRules::noApplicationEvents, "Publisher", "ContextPublisher",
						"LedgerEvent", "CommitListener", "ModuleListener", "AggregateRoot", "ListenerHolder", "PayloadHolder", "DomainEventSource"),
				violation("transactions", ArchitectureRules::transactionsOnlyInApplication, "TransactionalController",
						"TransactionalMethod", "ProgrammaticTransaction", "OperationsTransaction",
						"ManagerTransaction", "ComposedTransaction"),
				violation("clock", ArchitectureRules::timeOnlyFromTheClock, "DateNow", "ZonedNow", "ReferenceNow",
						"SystemClock", "LegacyDate", "Millis", "InstantSourceNow", "ZonedCalendar", "LocaleCalendar",
						"BareCalendar", "CalendarInstance", "TickingClock", "CreationStamp", "UpdateStamp", "CurrentStamp",
						"GregorianInstance", "TimeNow", "OffsetDateTimeNow", "OffsetTimeNow", "ZonedDateTimeNow", "YearNow",
						"YearMonthNow", "MonthDayNow"),
				violation("cron", ArchitectureRules::scheduledCronDeclaresTheZone, "CronWithoutZone", "RepeatedCron",
						"CronInAnotherZone"),
				violation("permission", ArchitectureRules::everyEndpointDeclaresItsPermission, "Unannotated",
						"PackagePrivateEndpoint", "PrivateEndpoint", "FinalEndpoint", "PublicHelper",
						"UnknownPermission", "PermitAll", "RoleCheck", "AuthenticatedElsewhere", "PlainMvcController",
						"InheritedEndpoint", "StereotypeFromSuperclass", "StereotypeFromInterface", "ReadOnPost",
						"WriteOnGet", "NoVerb"),
				violation("springsecurity", ArchitectureRules::springSecurityOnlyInTheSecurityModule,
						"SecurityContextInDomain", "PreAuthorizeInService", "SecurityInPlatform",
						"PrincipalInController"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("violations")
	void theRuleFailsNamingEveryOffender(String fixture, Function<ArchitectureRules, ArchRule> rule,
			List<String> offenders) {
		String root = FIXTURES + fixture;
		ArchRule archRule = rule.apply(new ArchitectureRules(root));
		JavaClasses classes = new ClassFileImporter().importPackages(root);

		assertThatThrownBy(() -> archRule.check(classes)).isInstanceOfSatisfying(AssertionError.class,
				error -> assertThat(error.getMessage())
					.contains(offenders.stream().map(name -> "." + name).toArray(String[]::new)));
	}

	static Stream<Arguments> everyRule() {
		return violations().map(arguments -> Arguments.of(arguments.get()[0], arguments.get()[1]));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("everyRule")
	void theRuleAcceptsCompliantCode(String fixture, Function<ArchitectureRules, ArchRule> rule) {
		String root = FIXTURES + "compliant";
		JavaClasses classes = new ClassFileImporter().importPackages(root);

		assertThat(classes).isNotEmpty();
		rule.apply(new ArchitectureRules(root)).check(classes);
	}

	private static Arguments violation(String fixture, Function<ArchitectureRules, ArchRule> rule, String... offenders) {
		return Arguments.of(fixture, rule, List.of(offenders));
	}

}
