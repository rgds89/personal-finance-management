package br.com.personal.finance.archfixtures.pdfdisk.importing.extract;

import org.apache.pdfbox.io.MemoryUsageSetting;

/** Viola o AD-11 de importação. */
public class TempFileOnly {

	public Object setting() {
		return MemoryUsageSetting.setupTempFileOnly();
	}

}
