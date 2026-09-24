package br.com.fastshop.gan.listacasamento.domain;

import java.math.BigDecimal;

/** Resposta da operação {@code "BS"} (balance) de {@code MQOperacaoGC}. */
public record SaldoCredito(BigDecimal disponivel) {
}
