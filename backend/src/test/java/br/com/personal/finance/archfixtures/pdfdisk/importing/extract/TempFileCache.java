package br.com.personal.finance.archfixtures.pdfdisk.importing.extract;

import org.apache.pdfbox.io.IOUtils;

/** Viola o AD-11 de importação. */
public class TempFileCache {

	public Object cache() {
		return IOUtils.createTempFileOnlyStreamCache();
	}

}
