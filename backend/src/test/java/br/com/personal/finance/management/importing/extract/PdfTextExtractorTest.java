package br.com.personal.finance.management.importing.extract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.com.personal.finance.management.importing.SyntheticPdf;
import br.com.personal.finance.management.importing.extract.ExtractionException.Reason;
import br.com.personal.finance.management.importing.reader.ExtractedDocument;
import br.com.personal.finance.management.importing.reader.LineId;
import br.com.personal.finance.management.kernel.FileType;

class PdfTextExtractorTest {

	@TempDir
	static Path cache;

	private final PdfTextExtractor extractor = new PdfTextExtractor(cache);

	@Test
	void everyLineGetsItsPageAndNumberAndRepeatedSpacesAreJoined() throws Exception {
		ExtractedDocument document = this.extractor
			.extract(SyntheticPdf.of(List.of("Saldo    anterior", "01/12 PIX -10,00"), List.of("Fim")), null);

		assertThat(document.lines()).containsExactly(
				new ExtractedDocument.Line(new LineId(1, 1), "Saldo anterior"),
				new ExtractedDocument.Line(new LineId(1, 2), "01/12 PIX -10,00"),
				new ExtractedDocument.Line(new LineId(2, 1), "Fim"));
		assertThat(this.extractor.version()).isEqualTo("pdfbox@3.0.8");
	}

	@Test
	void aProtectedPdfOpensOnlyWithItsPassword() throws Exception {
		byte[] pdf = SyntheticPdf.protectedBy("segredo", List.of("Texto"));

		assertThat(this.extractor.extract(pdf, "segredo").lines()).hasSize(1);
		assertRefused(pdf, null, Reason.PASSWORD_REQUIRED);
		assertRefused(pdf, "", Reason.PASSWORD_REQUIRED);
		assertRefused(pdf, "errada", Reason.WRONG_PASSWORD);
	}

	@Test
	void aBrokenPdfAndAPdfWithoutTextAreRefused() {
		assertRefused("%PDF-1.7 lixo".getBytes(StandardCharsets.US_ASCII), null, Reason.CORRUPTED);
		assertRefused(SyntheticPdf.of(List.of()), null, Reason.NO_TEXT);
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			'%PDF-1.7', PDF
			'lixo antes %PDF-1.4', PDF
			'OFXHEADER:100', OFX
			'  \n  OFXHEADER:100', OFX
			'\u00EF\u00BB\u00BF<?xml version="1.0"?> <?OFX OFXHEADER="200"?>', OFX
			'<?xml version="1.0"?><?OFX OFXHEADER="200"?>', OFX
			""")
	void theSignatureTellsTheFileType(String start, FileType type) {
		assertThat(FileSignature.of(start.getBytes(StandardCharsets.ISO_8859_1))).contains(type);
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			''
			'data;valor'
			'<?xml version="1.0"?><nota/>'
			'<?xml'
			""")
	void anythingElseHasNoType(String start) {
		assertThat(FileSignature.of(start.getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
	}

	private void assertRefused(byte[] pdf, String password, Reason reason) {
		assertThatExceptionOfType(ExtractionException.class).isThrownBy(() -> this.extractor.extract(pdf, password))
			.satisfies(e -> assertThat(e.reason()).isEqualTo(reason));
	}

}
