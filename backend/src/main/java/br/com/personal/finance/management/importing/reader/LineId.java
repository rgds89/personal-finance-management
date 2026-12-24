package br.com.personal.finance.management.importing.reader;

/** A linha no documento (AD-3 de importação): página e linha, a partir de 1, na ordem da extração. */
public record LineId(int page, int line) {
}
