package br.com.personal.finance.management.household.api;

/** O que outro módulo pergunta sobre os membros da família. */
public interface MemberLookup {

	boolean exists(Long memberId);

}
