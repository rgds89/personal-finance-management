package br.com.personal.finance.management.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.repository.Repository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import br.com.personal.finance.management.security.api.Permission;

/**
 * As fronteiras dos spines de sistema e de segurança como regras ArchUnit, parametrizadas pelo pacote raiz: as
 * mesmas regras rodam no código de produção e nos fixtures que as violam. Mudar a matriz de setas ou a tabela de
 * donos é mudar o spine (AD-1, AD-2).
 */
final class ArchitectureRules {

	/** AD-1: módulo de origem → módulos de destino. {@code security} é destino de todos e por isso não se repete. */
	static final Map<String, Set<String>> ARROWS = Map.ofEntries(
			Map.entry("security", Set.of()),
			Map.entry("household", Set.of()),
			Map.entry("accounts", Set.of("household")),
			Map.entry("importing", Set.of("ledger", "classification", "planning", "accounts")),
			Map.entry("ledger", Set.of("accounts", "calendar")),
			Map.entry("classification", Set.of("ledger", "planning", "accounts", "household")),
			Map.entry("planning", Set.of("ledger", "accounts", "calendar", "settings")),
			Map.entry("payroll", Set.of("planning", "classification", "ledger", "household", "calendar", "settings")),
			Map.entry("calendar", Set.of()),
			Map.entry("settings", Set.of()),
			Map.entry("insights", Set.of("calendar", "settings")));

	/** AD-2: tabela → único módulo dono. */
	static final Map<String, String> TABLE_OWNERS = tableOwners();

	private static final Set<String> TRANSACTIONAL = Set.of("org.springframework.transaction.annotation.Transactional",
			"jakarta.transaction.Transactional");

	private static final Set<String> NAMED_NATIVE_QUERIES = Set.of("jakarta.persistence.NamedNativeQuery",
			"jakarta.persistence.NamedNativeQueries", "org.hibernate.annotations.NamedNativeQuery",
			"org.hibernate.annotations.NamedNativeQueries");

	private static final Set<String> TIME_TYPES = Set.of("java.time.LocalDate", "java.time.LocalDateTime",
			"java.time.LocalTime", "java.time.Instant", "java.time.OffsetDateTime", "java.time.OffsetTime",
			"java.time.ZonedDateTime", "java.time.Year", "java.time.YearMonth", "java.time.MonthDay");

	/** AD-8 do spine de segurança: as únicas rotas liberadas a qualquer sessão. */
	private static final Set<String> OPEN_TO_ANY_SESSION = Set.of("/api/me", "/api/logout");

	/** AD-9: só estes verbos alteram estado, e só eles passam pelo CSRF. */
	private static final Set<RequestMethod> CHANGES_STATE = Set.of(RequestMethod.POST, RequestMethod.PUT,
			RequestMethod.PATCH, RequestMethod.DELETE);

	private static final Pattern HAS_AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");

	private static final Set<String> PERMISSIONS = Arrays.stream(Permission.values())
		.map(Permission::value)
		.collect(Collectors.toUnmodifiableSet());

	private final String root;

	ArchitectureRules(String root) {
		this.root = root;
	}

	ArchRule onlyKnownPackages() {
		return rule("ficar em kernel, platform ou num módulo do AD-1", (clazz, events) -> {
			String top = topPackage(clazz);
			boolean application = top.isEmpty() && clazz.isAnnotatedWith(SpringBootApplication.class);
			if (!application && !top.equals("kernel") && !top.equals("platform") && !ARROWS.containsKey(top)) {
				violation(events, clazz, clazz.getName() + " não está em nenhum pacote conhecido");
			}
		});
	}

	ArchRule onlyAllowedArrows() {
		return rule("depender só dos módulos das setas do AD-1", (clazz, events) -> forEachModuleDependency(clazz,
				(dependency, target) -> {
					String origin = topPackage(clazz);
					if (!target.equals("security") && !ARROWS.getOrDefault(origin, Set.of()).contains(target)) {
						violation(events, clazz, "seta " + origin + " → " + target + " não existe: "
								+ dependency.getDescription());
					}
				}));
	}

	/**
	 * AD-1: toda seta parte de {@code <origem>.application}; o {@code security.api} é de todas as camadas. A exceção é
	 * o {@code importing.persist}, que grava pela API dos donos das tabelas (spine de importação).
	 */
	ArchRule arrowsStartAtApplication() {
		return rule("usar outro módulo só a partir de <origem>.application", (clazz, events) -> forEachModuleDependency(
				clazz, (dependency, target) -> {
					boolean origin = in(clazz, topPackage(clazz) + ".application") || in(clazz, "importing.persist");
					if (!target.equals("security") && !origin) {
						violation(events, clazz, "seta fora de application: " + dependency.getDescription());
					}
				}));
	}

	ArchRule onlyApiAcrossModules() {
		return rule("usar de outro módulo (e do platform) só o subpacote api", (clazz, events) -> {
			forEachModuleDependency(clazz, (dependency, target) -> {
				if (!in(dependency.getTargetClass(), target + ".api")) {
					violation(events, clazz, "pacote interno de " + target + ": " + dependency.getDescription());
				}
			});
			if (ARROWS.containsKey(topPackage(clazz))) {
				for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
					JavaClass target = dependency.getTargetClass().getBaseComponentType();
					if (topPackage(target).equals("platform") && !in(target, "platform.api")) {
						violation(events, clazz, "pacote interno de platform: " + dependency.getDescription());
					}
				}
			}
		});
	}

	ArchRule apiHasOnlyContracts() {
		return rule("ter em api só interfaces, records e enums, sem JPA nem Spring Web", (clazz, events) -> {
			String[] segments = relative(clazz).split("\\.");
			if (segments.length < 2 || !segments[1].equals("api") || clazz.isAnonymousClass()) {
				return;
			}
			if (!clazz.isInterface() && !clazz.isRecord() && !clazz.isEnum()) {
				violation(events, clazz, clazz.getName() + " não é interface, record nem enum");
			}
			if (clazz.isAssignableTo(Repository.class)) {
				violation(events, clazz, clazz.getName() + " é um repositório");
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				String target = dependency.getTargetClass().getBaseComponentType().getPackageName();
				if (startsWithAny(target, "jakarta.persistence", "jakarta.servlet", "org.springframework.web",
						"org.springframework.http")) {
					violation(events, clazz, "tipo de JPA ou de web em api: " + dependency.getDescription());
				}
			}
		});
	}

	ArchRule noCycles() {
		return slices().matching(this.root + ".(*)..").should().beFreeOfCycles().allowEmptyShould(true);
	}

	ArchRule kernelUsesOnlyTheJdk() {
		return rule("usar no kernel só o JDK", (clazz, events) -> {
			if (!topPackage(clazz).equals("kernel")) {
				return;
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				JavaClass target = dependency.getTargetClass().getBaseComponentType();
				if (!target.isPrimitive() && !startsWithAny(target.getPackageName(), "java", "javax")
						&& !in(target, "kernel")) {
					violation(events, clazz, "kernel depende de fora do JDK: " + dependency.getDescription());
				}
			}
		});
	}

	ArchRule crossCuttingDoesNotImportModules() {
		return rule("não importar módulo a partir de kernel ou platform", (clazz, events) -> {
			String origin = topPackage(clazz);
			if (!origin.equals("kernel") && !origin.equals("platform")) {
				return;
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				if (ARROWS.containsKey(topPackage(dependency.getTargetClass().getBaseComponentType()))) {
					violation(events, clazz, origin + " importa módulo: " + dependency.getDescription());
				}
			}
		});
	}

	ArchRule entitiesAndRepositoriesBelongToTheTableOwner() {
		return rule("manter entidade e repositório no módulo dono da tabela", (clazz, events) -> {
			String module = topPackage(clazz);
			if (in(clazz, module + ".api") || in(clazz, module + ".web")) {
				for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
					if (dependency.getTargetClass()
						.getBaseComponentType()
						.isAnnotatedWith("jakarta.persistence.Entity")) {
						violation(events, clazz, "entidade em api ou web (AD-5): " + dependency.getDescription());
					}
				}
			}
			if (clazz.isAnnotatedWith("jakarta.persistence.Entity")) {
				String table = tableOf(clazz.reflect());
				String owner = TABLE_OWNERS.get(table);
				if (owner == null) {
					violation(events, clazz, clazz.getName() + " sem @Table de uma tabela do AD-2: '" + table + "'");
				}
				else if (!owner.equals(module)) {
					violation(events, clazz, clazz.getName() + ": a tabela " + table + " é de " + owner);
				}
				else if (in(clazz, module + ".web")) {
					violation(events, clazz, clazz.getName() + ": entidade não fica em web (AD-5)");
				}
			}
			if (clazz.isAssignableTo(Repository.class)) {
				Class<?> entity = ResolvableType.forClass(clazz.reflect()).as(Repository.class).getGeneric(0).resolve();
				if (entity != null) {
					String owner = TABLE_OWNERS.get(tableOf(entity));
					if (owner == null || !owner.equals(module)) {
						violation(events, clazz, clazz.getName() + ": repositório de " + entity.getSimpleName()
								+ " fora do módulo dono");
					}
				}
			}
		});
	}

	ArchRule sqlOnlyInInsightsAndPersistence() {
		return rule("usar JDBC e SQL nativo só em insights e <modulo>.persistence", (clazz, events) -> {
			String[] segments = relative(clazz).split("\\.");
			boolean persistence = segments.length > 1 && ARROWS.containsKey(segments[0]) && segments[1].equals("persistence");
			if (segments[0].equals("insights") || persistence) {
				return;
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				JavaClass target = dependency.getTargetClass().getBaseComponentType();
				if (startsWithAny(target.getPackageName(), "org.springframework.jdbc", "javax.sql")
						|| Set.of("java.sql.Connection", "java.sql.Statement", "java.sql.PreparedStatement",
								"java.sql.DriverManager").contains(target.getName())) {
					violation(events, clazz, "JDBC fora do lugar: " + dependency.getDescription());
				}
			}
			for (JavaAccess<?> access : clazz.getCodeUnitAccessesFromSelf()) {
				if (Set.of("createNativeQuery", "createNativeMutationQuery", "createStoredProcedureQuery")
					.contains(access.getName())) {
					violation(events, clazz, "SQL nativo: " + access.getDescription());
				}
			}
			if (NAMED_NATIVE_QUERIES.stream().anyMatch(clazz::isAnnotatedWith)) {
				violation(events, clazz, "SQL nativo nomeado em " + clazz.getName());
			}
			for (JavaMethod method : clazz.getMethods()) {
				boolean nativeQuery = method.isAnnotatedWith("org.springframework.data.jpa.repository.NativeQuery")
						|| method.tryGetAnnotationOfType("org.springframework.data.jpa.repository.Query")
							.map(query -> Boolean.TRUE.equals(query.get("nativeQuery").orElse(false)))
							.orElse(false);
				if (nativeQuery) {
					violation(events, clazz, "SQL nativo em " + method.getFullName());
				}
			}
		});
	}

	ArchRule noApplicationEvents() {
		return rule("não usar eventos de aplicação (AD-3); só o platform ouve os do Spring", (clazz, events) -> {
			boolean platform = topPackage(clazz).equals("platform");
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				String target = dependency.getTargetClass().getBaseComponentType().getName();
				boolean transactionalListener = target
					.equals("org.springframework.transaction.event.TransactionalEventListener");
				// ApplicationEvent casa também ApplicationEventPublisher e o multicaster.
				boolean event = target.startsWith("org.springframework.context.ApplicationEvent")
						|| startsWithAny(target, "org.springframework.context.ApplicationListener",
								"org.springframework.context.event",
								"org.springframework.context.PayloadApplicationEvent",
								"org.springframework.data.domain.AbstractAggregateRoot",
								"org.springframework.data.domain.DomainEvents");
				if (transactionalListener || (event && !platform)) {
					violation(events, clazz, "evento de aplicação: " + dependency.getDescription());
				}
			}
			if (!platform) {
				for (JavaAccess<?> access : clazz.getCodeUnitAccessesFromSelf()) {
					if (access.getName().equals("publishEvent")) {
						violation(events, clazz, "evento de aplicação: " + access.getDescription());
					}
				}
			}
		});
	}

	ArchRule transactionsOnlyInApplication() {
		return rule("abrir transação só em <modulo>.application (AD-5)", (clazz, events) -> {
			String[] segments = relative(clazz).split("\\.");
			if (segments.length > 1 && ARROWS.containsKey(segments[0]) && segments[1].equals("application")) {
				return;
			}
			if (isTransactional(clazz)) {
				violation(events, clazz, clazz.getName() + " é @Transactional");
			}
			for (JavaCodeUnit codeUnit : clazz.getCodeUnits()) {
				if (isTransactional(codeUnit)) {
					violation(events, clazz, codeUnit.getFullName() + " é @Transactional");
				}
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				if (Set.of("org.springframework.transaction.support.TransactionTemplate",
						"org.springframework.transaction.support.TransactionOperations",
						"org.springframework.transaction.PlatformTransactionManager")
					.contains(dependency.getTargetClass().getName())) {
					violation(events, clazz, "transação programática: " + dependency.getDescription());
				}
			}
		});
	}

	/** AD-11 de importação: o PDF é aberto dos bytes, e o PDFBox não usa armazenamento em disco. */
	ArchRule pdfStaysInMemory() {
		return rule("não abrir PDF por arquivo nem usar o armazenamento em disco do PDFBox em importing", (clazz, events) -> {
			if (!topPackage(clazz).equals("importing")) {
				return;
			}
			for (JavaAccess<?> access : clazz.getCodeUnitAccessesFromSelf()) {
				String owner = access.getTargetOwner().getName();
				String name = access.getName();
				boolean loadsFromFile = owner.equals("org.apache.pdfbox.Loader") && name.equals("loadPDF")
						&& access.getTarget() instanceof CodeUnitAccessTarget target
						&& target.getRawParameterTypes().get(0).getName().equals("java.io.File");
				if (loadsFromFile || owner.equals("org.apache.pdfbox.io.RandomAccessReadBufferedFile")
						|| Set.of("setupTempFileOnly", "setupMixed", "createTempFileOnlyStreamCache").contains(name)
								&& owner.startsWith("org.apache.pdfbox.")) {
					violation(events, clazz, "PDF em disco: " + access.getDescription());
				}
			}
		});
	}

	/** AD-9: fora do platform, "agora" só a partir do {@code Clock} injetado. */
	ArchRule timeOnlyFromTheClock() {
		return rule("obter data e hora só pelo Clock (AD-9)", (clazz, events) -> {
			if (topPackage(clazz).equals("platform")) {
				return;
			}
			for (JavaAccess<?> access : clazz.getCodeUnitAccessesFromSelf()) {
				if (readsTheMachineClock(access)) {
					violation(events, clazz, "relógio da máquina: " + access.getDescription());
				}
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				if (startsWithAny(dependency.getTargetClass().getName(),
						"org.hibernate.annotations.CreationTimestamp", "org.hibernate.annotations.UpdateTimestamp",
						"org.hibernate.annotations.CurrentTimestamp")) {
					violation(events, clazz, "data gerada pelo Hibernate: " + dependency.getDescription());
				}
			}
		});
	}

	ArchRule scheduledCronDeclaresTheZone() {
		return rule("declarar zone = America/Sao_Paulo em todo @Scheduled(cron) (AD-9)", (clazz, events) -> {
			for (JavaMethod method : clazz.getMethods()) {
				if (!method.isAnnotatedWith(Scheduled.class)
						&& !method.isAnnotatedWith("org.springframework.scheduling.annotation.Schedules")) {
					continue;
				}
				for (Scheduled scheduled : method.reflect().getAnnotationsByType(Scheduled.class)) {
					if (!scheduled.cron().isEmpty() && !scheduled.zone().equals("America/Sao_Paulo")) {
						violation(events, clazz, "cron sem o fuso: " + method.getFullName());
					}
				}
			}
		});
	}

	/**
	 * AD-8 do spine de segurança: toda rota declara a sua permissão. Vale para os métodos públicos e para os
	 * mapeados de qualquer visibilidade, inclusive os herdados, porque o Spring MVC atende todos eles. A rota
	 * declara o verbo HTTP; {@code :write} cobre o que altera estado, e só isso (AD-8, AD-9).
	 */
	ArchRule everyEndpointDeclaresItsPermission() {
		return rule("declarar @PreAuthorize com uma permissão do enum em todo método de controller", (clazz, events) -> {
			if (!isController(clazz)) {
				return;
			}
			for (JavaMethod method : clazz.getAllMethods()) {
				boolean mapped = method.isAnnotatedWith(RequestMapping.class)
						|| method.isMetaAnnotatedWith(RequestMapping.class);
				if (!method.getOwner().getPackageName().startsWith(this.root)
						|| method.getModifiers().contains(JavaModifier.SYNTHETIC)
						|| !mapped && !method.getModifiers().contains(JavaModifier.PUBLIC)) {
					continue;
				}
				String name = clazz.getName() + "#" + method.getName();
				if (Stream.of(JavaModifier.PRIVATE, JavaModifier.FINAL, JavaModifier.STATIC)
					.anyMatch(method.getModifiers()::contains)) {
					violation(events, clazz, name + " é private, final ou static: o @PreAuthorize não é aplicado");
				}
				else if (!method.isAnnotatedWith(PreAuthorize.class)) {
					violation(events, clazz, name + " sem @PreAuthorize");
				}
				else {
					String expression = method.getAnnotationOfType(PreAuthorize.class).value();
					if (!isAllowed(expression, clazz, method)) {
						violation(events, clazz, name + ": @PreAuthorize não permitido: " + expression);
					}
					else {
						verbProblem(expression, clazz, method)
							.ifPresent(problem -> violation(events, clazz, name + ": " + problem));
					}
				}
			}
		});
	}

	/** AD-11 do spine de segurança: o domínio conhece só {@code security.api}, nunca o Spring Security. */
	ArchRule springSecurityOnlyInTheSecurityModule() {
		return rule("usar Spring Security só em security; fora dele, só @PreAuthorize em controller", (clazz, events) -> {
			if (topPackage(clazz).equals("security")) {
				return;
			}
			for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
				JavaClass target = dependency.getTargetClass().getBaseComponentType();
				boolean preAuthorizeOnController = target.getName().equals(PreAuthorize.class.getName())
						&& isController(clazz);
				if (target.getPackageName().startsWith("org.springframework.security") && !preAuthorizeOnController) {
					violation(events, clazz, "Spring Security fora de security: " + dependency.getDescription());
				}
			}
		});
	}

	private static boolean isController(JavaClass clazz) {
		// Como o Spring MVC reconhece o handler: direto, composto ou herdado de superclasse ou interface.
		return AnnotatedElementUtils.hasAnnotation(clazz.reflect(), Controller.class);
	}

	private static boolean isAllowed(String expression, JavaClass controller, JavaMethod method) {
		Matcher authority = HAS_AUTHORITY.matcher(expression);
		if (authority.matches()) {
			return PERMISSIONS.contains(authority.group(1));
		}
		if (!expression.equals("isAuthenticated()")) {
			return false;
		}
		RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method.reflect(), RequestMapping.class);
		if (mapping == null) {
			return false;
		}
		RequestMapping prefix = AnnotatedElementUtils.findMergedAnnotation(controller.reflect(), RequestMapping.class);
		return paths(prefix).stream()
			.allMatch(start -> paths(mapping).stream().allMatch(end -> OPEN_TO_ANY_SESSION.contains(start + end)));
	}

	/** O que há de errado entre o verbo da rota e a permissão dela; vazio para método que não é rota. */
	private static Optional<String> verbProblem(String expression, JavaClass controller, JavaMethod method) {
		RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method.reflect(), RequestMapping.class);
		if (mapping == null) {
			return Optional.empty();
		}
		RequestMapping prefix = AnnotatedElementUtils.findMergedAnnotation(controller.reflect(), RequestMapping.class);
		// O Spring MVC soma os verbos da classe aos do método.
		Set<RequestMethod> verbs = Stream.of(prefix, mapping)
			.filter(Objects::nonNull)
			.flatMap(declared -> Arrays.stream(declared.method()))
			.collect(Collectors.toSet());
		if (verbs.isEmpty()) {
			return Optional.of("rota sem verbo HTTP: atende também GET, sem CSRF");
		}
		Matcher authority = HAS_AUTHORITY.matcher(expression);
		if (!authority.matches()) {
			return Optional.empty();
		}
		boolean write = authority.group(1).endsWith(":write");
		if (!write && verbs.stream().anyMatch(CHANGES_STATE::contains)) {
			return Optional.of("POST, PUT, PATCH e DELETE exigem uma permissão :write");
		}
		if (write && !CHANGES_STATE.containsAll(verbs)) {
			return Optional.of("GET, HEAD, OPTIONS e TRACE não alteram estado: não podem exigir :write");
		}
		return Optional.empty();
	}

	private static List<String> paths(RequestMapping mapping) {
		return mapping == null || mapping.path().length == 0 ? List.of("") : List.of(mapping.path());
	}

	private static boolean readsTheMachineClock(JavaAccess<?> access) {
		String owner = access.getTargetOwner().getName();
		String name = access.getName();
		List<String> parameters = access.getTarget() instanceof CodeUnitAccessTarget target
				? target.getRawParameterTypes().stream().map(JavaClass::getName).toList()
				: List.of();
		if (TIME_TYPES.contains(owner) && name.equals("now")) {
			return !parameters.equals(List.of("java.time.Clock"));
		}
		if (owner.equals("java.time.Clock")) {
			return name.startsWith("system") || name.startsWith("tick") && parameters.size() == 1
					&& parameters.get(0).equals("java.time.ZoneId");
		}
		if (owner.equals("java.time.InstantSource")) {
			return name.equals("system");
		}
		if (owner.equals("java.util.Date")) {
			return name.equals("<init>") && parameters.isEmpty();
		}
		// Sem data explícita, o construtor lê o relógio, com ou sem fuso e idioma.
		if (owner.equals("java.util.GregorianCalendar")) {
			return name.equals("getInstance") || name.equals("<init>")
					&& parameters.stream().allMatch(Set.of("java.util.TimeZone", "java.util.Locale")::contains);
		}
		return owner.equals("java.util.Calendar") && name.equals("getInstance")
				|| owner.equals("java.lang.System") && name.equals("currentTimeMillis");
	}

	private static boolean isTransactional(CanBeAnnotated target) {
		return TRANSACTIONAL.stream()
			.anyMatch(annotation -> target.isAnnotatedWith(annotation) || target.isMetaAnnotatedWith(annotation));
	}

	private ArchRule rule(String description, BiConsumer<JavaClass, ConditionEvents> check) {
		return classes().should(new ArchCondition<JavaClass>(description) {
			@Override
			public void check(JavaClass clazz, ConditionEvents events) {
				check.accept(clazz, events);
			}
		}).allowEmptyShould(true);
	}

	private static void violation(ConditionEvents events, JavaClass clazz, String message) {
		events.add(SimpleConditionEvent.violated(clazz, message));
	}

	/** Dependências de um módulo para outro módulo. */
	private void forEachModuleDependency(JavaClass clazz, BiConsumer<Dependency, String> consumer) {
		String origin = topPackage(clazz);
		if (!ARROWS.containsKey(origin)) {
			return;
		}
		for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
			String target = topPackage(dependency.getTargetClass().getBaseComponentType());
			if (ARROWS.containsKey(target) && !target.equals(origin)) {
				consumer.accept(dependency, target);
			}
		}
	}

	/** O pacote da classe abaixo da raiz; vazio na própria raiz e fora dela. */
	private String relative(JavaClass clazz) {
		String name = clazz.getPackageName();
		return name.startsWith(this.root + ".") ? name.substring(this.root.length() + 1) : "";
	}

	private String topPackage(JavaClass clazz) {
		return Arrays.stream(relative(clazz).split("\\.")).findFirst().orElse("");
	}

	private boolean in(JavaClass clazz, String subpackage) {
		String relative = relative(clazz);
		return relative.equals(subpackage) || relative.startsWith(subpackage + ".");
	}

	private static boolean startsWithAny(String value, String... prefixes) {
		return Arrays.stream(prefixes).anyMatch(prefix -> value.equals(prefix) || value.startsWith(prefix + "."));
	}

	/** O nome em {@code @Table} da entidade; vazio quando não há. */
	private static String tableOf(Class<?> entity) {
		jakarta.persistence.Table table = entity.getAnnotation(jakarta.persistence.Table.class);
		return table == null ? "" : table.name().replace("`", "");
	}

	private static Map<String, String> tableOwners() {
		Map<String, List<String>> tables = Map.of(
				"security", List.of("app_user", "user_login"),
				"household", List.of("household_member"),
				"accounts", List.of("account", "account_import_format", "card"),
				"importing", List.of("import_batch", "import_line", "account_day_owner"),
				"ledger", List.of("ledger_entry", "card_statement", "installment_plan", "account_balance_snapshot"),
				"classification", List.of("category", "counterparty", "counterparty_alias", "classification_rule"),
				"planning", List.of("recurring_item", "recurring_occurrence", "debt_balance_snapshot", "budget"),
				"payroll", List.of("payslip", "payslip_line"),
				"calendar", List.of("holiday"),
				"settings", List.of("app_setting"));
		Map<String, String> owners = new LinkedHashMap<>();
		tables.forEach((module, names) -> names.forEach(name -> owners.put(name, module)));
		return Map.copyOf(owners);
	}

}
