package br.com.personal.finance.management.platform.api;

/**
 * Trabalho reconciliador de um módulo (AD-10), implementado no módulo dono das tabelas que grava. É escrito como
 * "garante que existe": rodar duas vezes não muda nada. O {@code JobRunner} já roda o job com o {@link WriteGate}
 * tomado, então o job não o toma de novo.
 */
public interface Job {

	JobStage stage();

	void run(JobTrigger trigger);

}
