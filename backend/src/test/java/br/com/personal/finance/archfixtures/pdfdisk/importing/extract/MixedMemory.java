package br.com.personal.finance.archfixtures.pdfdisk.importing.extract;

import org.apache.pdfbox.io.MemoryUsageSetting;

/** Viola o AD-11 de importação. */
public class MixedMemory {

	public Object setting() {
		return MemoryUsageSetting.setupMixed(1024);
	}

}
