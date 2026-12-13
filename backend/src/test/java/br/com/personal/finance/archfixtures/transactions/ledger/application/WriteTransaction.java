package br.com.personal.finance.archfixtures.transactions.ledger.application;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import org.springframework.transaction.annotation.Transactional;

/** Anotação composta: fica em application para só o uso fora dela ser violação. */
@Transactional
@Retention(RetentionPolicy.RUNTIME)
public @interface WriteTransaction {
}
