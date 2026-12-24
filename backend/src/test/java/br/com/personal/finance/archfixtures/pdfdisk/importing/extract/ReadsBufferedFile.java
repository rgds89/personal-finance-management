package br.com.personal.finance.archfixtures.pdfdisk.importing.extract;

import java.io.IOException;

import org.apache.pdfbox.io.RandomAccessReadBufferedFile;

/** Viola o AD-11 de importação. */
public class ReadsBufferedFile {

	public void open(String path) throws IOException {
		new RandomAccessReadBufferedFile(path).close();
	}

}
