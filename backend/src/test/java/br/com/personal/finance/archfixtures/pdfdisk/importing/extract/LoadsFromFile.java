package br.com.personal.finance.archfixtures.pdfdisk.importing.extract;

import java.io.File;
import java.io.IOException;

import org.apache.pdfbox.Loader;

/** Viola o AD-11 de importação. */
public class LoadsFromFile {

	public void open(File file) throws IOException {
		Loader.loadPDF(file).close();
	}

}
