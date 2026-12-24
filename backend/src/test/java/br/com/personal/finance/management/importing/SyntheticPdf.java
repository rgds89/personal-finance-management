package br.com.personal.finance.management.importing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** PDF gerado no próprio teste: nenhum arquivo real entra no repositório (AD-13 de importação). */
public final class SyntheticPdf {

	private SyntheticPdf() {
	}

	/** Uma página por lista de linhas; lista vazia é uma página sem texto. */
	@SafeVarargs
	public static byte[] of(List<String>... pages) {
		return write(null, pages);
	}

	@SafeVarargs
	public static byte[] protectedBy(String password, List<String>... pages) {
		return write(password, pages);
	}

	private static byte[] write(String password, List<String>[] pages) {
		try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
			for (List<String> lines : pages) {
				PDPage page = new PDPage();
				pdf.addPage(page);
				try (PDPageContentStream content = new PDPageContentStream(pdf, page)) {
					content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
					int y = 700;
					for (String line : lines) {
						content.beginText();
						content.newLineAtOffset(50, y);
						content.showText(line);
						content.endText();
						y -= 20;
					}
				}
			}
			if (password != null) {
				StandardProtectionPolicy policy = new StandardProtectionPolicy("dono", password,
						new AccessPermission());
				policy.setEncryptionKeyLength(128);
				pdf.protect(policy);
			}
			pdf.save(bytes);
			return bytes.toByteArray();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
