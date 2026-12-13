package br.com.personal.finance.archfixtures.kernelspring.kernel;

import org.springframework.util.StringUtils;

public class SpringInKernel {

	boolean has(String value) {
		return StringUtils.hasText(value);
	}

}
