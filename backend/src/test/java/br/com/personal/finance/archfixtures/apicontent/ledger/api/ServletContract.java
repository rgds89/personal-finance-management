package br.com.personal.finance.archfixtures.apicontent.ledger.api;

import jakarta.servlet.http.HttpServletRequest;

public record ServletContract(HttpServletRequest request) {
}
