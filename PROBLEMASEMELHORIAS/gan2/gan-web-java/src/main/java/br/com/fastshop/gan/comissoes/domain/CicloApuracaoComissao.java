package br.com.fastshop.gan.comissoes.domain;

import java.time.LocalDate;

/**
 * Ciclo de apuração de Comissão Mista: dia 24 de um mês até dia 23 do mês seguinte — não o mês
 * calendário. Ver {@code CalculaPeriodoVigenciaComissao} (`lib_m1.prg:13659-13691`) e
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, seção "Ciclo de apuração".
 */
public record CicloApuracaoComissao(LocalDate inicio, LocalDate fim) {
}
