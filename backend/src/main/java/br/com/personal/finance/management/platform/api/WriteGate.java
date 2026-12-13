package br.com.personal.finance.management.platform.api;

import java.util.Optional;

/**
 * Portão de escrita em memória, um só na aplicação (AD-17): importação, ajuste e jobs não gravam ao mesmo tempo.
 * A edição comum do usuário não o toma. Não é reentrante: quem já tem o portão não o pede de novo.
 */
public interface WriteGate {

	/** Sem espera: vazio quando o portão está ocupado (a importação e o ajuste respondem 409). */
	Optional<Permit> tryAcquire();

	/** Espera o portão ficar livre (os jobs). */
	Permit acquire();

	/** O portão tomado; {@link #close()} o devolve, e chamá-lo de novo não faz nada. */
	interface Permit extends AutoCloseable {

		@Override
		void close();

	}

}
