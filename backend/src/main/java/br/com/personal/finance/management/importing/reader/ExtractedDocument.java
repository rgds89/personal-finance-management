package br.com.personal.finance.management.importing.reader;

import java.util.List;

/** O texto de um arquivo, linha a linha. Só existe em memória e nunca vai para o log (AD-11 de importação). */
public record ExtractedDocument(List<Line> lines) {

	public ExtractedDocument {
		lines = List.copyOf(lines);
	}

	public record Line(LineId id, String text) {
	}

}
