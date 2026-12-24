package br.com.personal.finance.management.importing.extract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Version;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.com.personal.finance.management.importing.extract.ExtractionException.Reason;
import br.com.personal.finance.management.importing.reader.ExtractedDocument;
import br.com.personal.finance.management.importing.reader.LineId;

/**
 * O texto de um PDF, só em memória (AD-11 de importação). A única escrita em disco é o cache de fontes do PDFBox,
 * que guarda caminhos e métricas das fontes do sistema.
 */
@Component
public class PdfTextExtractor {

	/**
	 * O teto do {@code streamCache}, onde o PDFBox guarda os streams que cria ou escreve. A descompactação na leitura
	 * não passa por ele, então o limite não protege o heap de um PDF malicioso.
	 */
	private static final long MEMORY_LIMIT = 256L * 1024 * 1024;

	private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0]+");

	PdfTextExtractor(@Value("${app.importing.pdfbox-font-cache:${user.home}/.cache/personal-finance/pdfbox}") Path cache) {
		try {
			Files.createDirectories(cache);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		System.setProperty("pdfbox.fontcache", cache.toAbsolutePath().toString());
	}

	/** O que entra no {@code parser_version} do batch (AD-12 de importação). */
	public String version() {
		return "pdfbox@" + Version.getVersion();
	}

	/** @param password nula quando nenhuma foi informada */
	public ExtractedDocument extract(byte[] file, String password) throws ExtractionException {
		boolean informed = password != null && !password.isEmpty();
		try (PDDocument pdf = Loader.loadPDF(file, informed ? password : "", null, null,
				MemoryUsageSetting.setupMainMemoryOnly(MEMORY_LIMIT).streamCache)) {
			List<ExtractedDocument.Line> lines = lines(pdf);
			if (lines.isEmpty()) {
				throw new ExtractionException(Reason.NO_TEXT);
			}
			return new ExtractedDocument(lines);
		}
		catch (InvalidPasswordException e) {
			throw new ExtractionException(informed ? Reason.WRONG_PASSWORD : Reason.PASSWORD_REQUIRED);
		}
		catch (IOException e) {
			throw new ExtractionException(Reason.CORRUPTED);
		}
	}

	private static List<ExtractedDocument.Line> lines(PDDocument pdf) throws IOException {
		PDFTextStripper stripper = new PDFTextStripper();
		stripper.setLineSeparator("\n");
		List<ExtractedDocument.Line> lines = new ArrayList<>();
		for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
			stripper.setStartPage(page);
			stripper.setEndPage(page);
			int number = 0;
			for (String raw : stripper.getText(pdf).split("\n")) {
				String text = SPACES.matcher(raw).replaceAll(" ").strip();
				if (!text.isEmpty()) {
					lines.add(new ExtractedDocument.Line(new LineId(page, ++number), text));
				}
			}
		}
		return lines;
	}

}
