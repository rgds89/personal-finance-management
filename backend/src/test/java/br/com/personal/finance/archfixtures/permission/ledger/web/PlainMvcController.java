package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PlainMvcController {

	@GetMapping("/api/entries")
	public String entries() {
		return "";
	}

}
