package br.com.personal.finance.management.platform;

import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Component;

import br.com.personal.finance.management.platform.api.WriteGate;

/** {@link WriteGate} de uma instância só: o backend não tem segunda instância na v1. */
@Component
class SemaphoreWriteGate implements WriteGate {

	private final Semaphore semaphore = new Semaphore(1, true);

	@Override
	public Optional<Permit> tryAcquire() {
		return semaphore.tryAcquire() ? Optional.of(permit()) : Optional.empty();
	}

	@Override
	public Permit acquire() {
		semaphore.acquireUninterruptibly();
		return permit();
	}

	private Permit permit() {
		AtomicBoolean released = new AtomicBoolean();
		return () -> {
			if (released.compareAndSet(false, true)) {
				semaphore.release();
			}
		};
	}

}
