package br.com.personal.finance.management.security;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.personal.finance.management.security.api.Permission;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * AD-8 e AD-14 do spine de segurança: o enum {@link Permission} é igual aos client roles
 * não compostos do {@code finance-bff}, e o JSON do realm não guarda segredo nem usuário.
 */
class PermissionRealmSyncTest {

	private static final String CLIENT = "finance-bff";

	private static final String SECRET_PLACEHOLDER = "$(env:REALM_CLIENT_SECRET)";

	private static final Pattern SENSITIVE_KEY = Pattern.compile("password|credential|token|secret", Pattern.CASE_INSENSITIVE);

	private static final Pattern ENV_PLACEHOLDER = Pattern.compile("\\$\\(env:[A-Za-z_][A-Za-z0-9_]*\\)");

	private static final JsonNode REALM = readRealm();

	private static JsonNode readRealm() {
		for (String candidate : new String[] { "../docker/keycloak/realm-finance.json", "docker/keycloak/realm-finance.json" }) {
			Path path = Path.of(candidate);
			if (Files.exists(path)) {
				try {
					return JsonMapper.builder().build().readTree(Files.readString(path));
				}
				catch (IOException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		throw new IllegalStateException("docker/keycloak/realm-finance.json não encontrado");
	}

	private static List<JsonNode> clientRoles() {
		List<JsonNode> roles = new ArrayList<>();
		REALM.path("roles").path("client").path(CLIENT).forEach(roles::add);
		return roles;
	}

	private static Set<String> names(List<JsonNode> roles, boolean composite) {
		return roles.stream()
			.filter(r -> r.path("composite").asBoolean(false) == composite)
			.map(r -> r.path("name").asString())
			.collect(Collectors.toCollection(TreeSet::new));
	}

	private static Set<String> composedOf(String profile) {
		JsonNode role = clientRoles().stream()
			.filter(r -> profile.equals(r.path("name").asString()))
			.findFirst()
			.orElseThrow(() -> new AssertionError("perfil ausente no realm: " + profile));
		Set<String> composed = new TreeSet<>();
		role.path("composites").path("client").path(CLIENT).forEach(n -> composed.add(n.asString()));
		return composed;
	}

	private static Set<String> enumNames() {
		return Arrays.stream(Permission.values()).map(Permission::value).collect(Collectors.toCollection(TreeSet::new));
	}

	@Test
	void enumIsEqualToNonCompositeClientRoles() {
		assertThat(enumNames()).hasSize(23).isEqualTo(names(clientRoles(), false));
	}

	@Test
	void profilesAreCompositeAndFollowTheAd8Matrix() {
		assertThat(names(clientRoles(), true)).containsExactlyInAnyOrder("titular", "familiar", "consulta");

		Set<String> all = enumNames();
		Set<String> reads = all.stream().filter(n -> n.endsWith(":read")).collect(Collectors.toCollection(TreeSet::new));
		Set<String> familiar = new TreeSet<>(reads);
		familiar.addAll(Set.of("import:write", "planning:write", "payroll:write", "classification:write", "cash:write"));

		assertThat(composedOf("titular")).isEqualTo(all);
		assertThat(composedOf("familiar")).isEqualTo(familiar);
		assertThat(composedOf("consulta")).isEqualTo(reads);
	}

	@Test
	void realmHasNoLiteralSecretAndNoUsers() {
		List<String> problems = new ArrayList<>();
		scan(REALM, "$", problems);
		assertThat(problems).isEmpty();
	}

	@Test
	void secretGuardCatchesLiteralCredentialsInAnyKeyAndAcceptsEnvPlaceholders() {
		JsonNode bad = JsonMapper.builder().build().readTree("""
				{"smtpServer": {"password": "hunter2"}, "components": [{"config": {"bindCredential": ["x"], "clientSecret": "abc"}}],
				 "clients": [{"registrationAccessToken": "tok"}], "accessTokenLifespan": 300}
				""");
		List<String> problems = new ArrayList<>();
		scan(bad, "$", problems);
		assertThat(problems).hasSize(3).anyMatch(p -> p.contains("smtpServer.password"))
			.anyMatch(p -> p.contains("clientSecret")).anyMatch(p -> p.contains("registrationAccessToken"));

		JsonNode good = JsonMapper.builder().build().readTree("""
				{"smtpServer": {"password": "$(env:SMTP_PASSWORD)"}, "accessTokenLifespan": 300}
				""");
		List<String> none = new ArrayList<>();
		scan(good, "$", none);
		assertThat(none).isEmpty();
	}

	private static void scan(JsonNode node, String path, List<String> problems) {
		if (node.isObject()) {
			node.properties().forEach(entry -> {
				String here = path + "." + entry.getKey();
				if ("users".equals(entry.getKey())) {
					problems.add("chave 'users' em " + here);
				}
				// Qualquer chave de credencial (password, credential, token, secret: smtpServer.password,
				// clientSecret, bindCredential, registrationAccessToken...) só aceita placeholder $(env:VAR),
				// lido pelo keycloak-config-cli. Valores não textuais (TTLs, flags) não são segredo.
				if (SENSITIVE_KEY.matcher(entry.getKey()).find() && entry.getValue().isString()
						&& !ENV_PLACEHOLDER.matcher(entry.getValue().asString()).matches()
						&& !List.of("true", "false", "").contains(entry.getValue().asString())) {
					problems.add("valor literal em chave sensível " + here);
				}
				scan(entry.getValue(), here, problems);
			});
		}
		else if (node.isArray()) {
			int i = 0;
			for (JsonNode child : node) {
				scan(child, path + "[" + i++ + "]", problems);
			}
		}
	}

	@Test
	void realmKeepsSecurityBaseline() {
		assertThat(REALM.path("realm").asString()).isEqualTo("finance");
		assertThat(REALM.path("registrationAllowed").asBoolean(true)).isFalse();
		assertThat(REALM.path("editUsernameAllowed").asBoolean(true)).isFalse();
		assertThat(REALM.path("bruteForceProtected").asBoolean(false)).isTrue();
		assertThat(REALM.path("sslRequired").asString()).isEqualTo("external");

		JsonNode client = null;
		for (JsonNode c : REALM.path("clients")) {
			if (CLIENT.equals(c.path("clientId").asString())) {
				client = c;
			}
		}
		assertThat(client).isNotNull();
		assertThat(client.path("publicClient").asBoolean(true)).isFalse();
		assertThat(client.path("standardFlowEnabled").asBoolean(false)).isTrue();
		assertThat(client.path("implicitFlowEnabled").asBoolean(true)).isFalse();
		assertThat(client.path("serviceAccountsEnabled").asBoolean(true)).isFalse();
		assertThat(client.path("directAccessGrantsEnabled").asBoolean(true)).isFalse();
		assertThat(client.path("secret").asString()).isEqualTo(SECRET_PLACEHOLDER);
		assertThat(client.path("attributes").path("pkce.code.challenge.method").asString()).isEqualTo("S256");
		assertThat(client.path("redirectUris")).extracting(JsonNode::asString)
			.containsExactly("http://localhost:8383/login/oauth2/code/keycloak");
		assertThat(client.path("webOrigins")).extracting(JsonNode::asString).containsExactly("http://localhost:3000");

		JsonNode mapper = null;
		for (JsonNode m : client.path("protocolMappers")) {
			if ("permissions".equals(m.path("name").asString())) {
				mapper = m;
			}
		}
		assertThat(mapper).as("mapper 'permissions' do client").isNotNull();
		// A forma do claim que o PermissionAuthoritiesMapper lê: os client roles do finance-bff, em lista.
		assertThat(mapper.path("protocolMapper").asString()).isEqualTo("oidc-usermodel-client-role-mapper");
		JsonNode config = mapper.path("config");
		assertThat(config.path("usermodel.clientRoleMapping.clientId").asString()).isEqualTo("finance-bff");
		assertThat(config.path("multivalued").asString()).isEqualTo("true");
		assertThat(config.path("claim.name").asString()).isEqualTo("permissions");
		assertThat(config.path("id.token.claim").asString()).isEqualTo("true");
		assertThat(config.path("access.token.claim").asString()).isEqualTo("false");
		assertThat(config.path("userinfo.token.claim").asString()).isEqualTo("false");
	}

}
