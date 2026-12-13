package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import br.com.personal.finance.management.platform.api.WriteGate;

class SemaphoreWriteGateTest {

	private final WriteGate gate = new SemaphoreWriteGate();

	@Test
	void anOccupiedGateRefusesWithoutWaiting() {
		WriteGate.Permit permit = this.gate.tryAcquire().orElseThrow();

		assertThat(this.gate.tryAcquire()).isEmpty();
		permit.close();
		assertThat(this.gate.tryAcquire()).isPresent();
	}

	@Test
	void closingAPermitTwiceDoesNotOpenTheGateForTwo() {
		WriteGate.Permit permit = this.gate.acquire();
		permit.close();
		permit.close();

		assertThat(this.gate.tryAcquire()).isPresent();
		assertThat(this.gate.tryAcquire()).isEmpty();
	}

	@Test
	void acquireWaitsUntilTheGateIsFree() throws Exception {
		WriteGate.Permit permit = this.gate.acquire();
		CompletableFuture<WriteGate.Permit> waiting = CompletableFuture.supplyAsync(this.gate::acquire);

		Thread.sleep(100);
		assertThat(waiting).isNotDone();

		permit.close();
		assertThat(waiting.get(5, TimeUnit.SECONDS)).isNotNull();
	}

}
