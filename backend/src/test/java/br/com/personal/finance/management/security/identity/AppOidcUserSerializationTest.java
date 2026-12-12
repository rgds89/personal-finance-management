package br.com.personal.finance.management.security.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;

/** O principal fica na sessão HTTP do Tomcat, que serializa a sessão ao reiniciar: tem de ser serializável. */
class AppOidcUserSerializationTest {

	@Test
	void principalSurvivesJavaSerialization() throws Exception {
		Instant now = Instant.now();
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-1", "preferred_username", "roger"));
		AppOidcUser user = new AppOidcUser(AuthorityUtils.NO_AUTHORITIES, token, null,
				new LinkedUser(7L, "roger", null));

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(user);
		}
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			AppOidcUser copy = (AppOidcUser) in.readObject();
			assertThat(copy.linkedUser()).isEqualTo(user.linkedUser());
			assertThat(copy.getPreferredUsername()).isEqualTo("roger");
		}
	}

}
