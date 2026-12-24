package br.com.personal.finance.management.importing.extract;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import br.com.personal.finance.management.kernel.FileType;

/** O tipo do arquivo pelo conteúdo, nunca pelo nome (AD-21 de importação). */
public final class FileSignature {

	private static final int WINDOW = 1024;

	private FileSignature() {
	}

	/** @return vazio quando não é PDF nem OFX */
	public static Optional<FileType> of(byte[] file) {
		// ISO-8859-1 casa um caractere por byte: as marcas são ASCII, qualquer que seja o charset do arquivo.
		String start = new String(file, 0, Math.min(file.length, WINDOW), StandardCharsets.ISO_8859_1);
		if (start.contains("%PDF")) {
			return Optional.of(FileType.PDF);
		}
		int from = start.startsWith("\u00EF\u00BB\u00BF") ? 3 : 0;
		while (from < start.length() && Character.isWhitespace(start.charAt(from))) {
			from++;
		}
		String text = start.substring(from);
		boolean ofx = text.startsWith("OFXHEADER:")
				|| text.startsWith("<?xml") && text.substring(text.indexOf('>') + 1).stripLeading().startsWith("<?OFX");
		return ofx ? Optional.of(FileType.OFX) : Optional.empty();
	}

}
