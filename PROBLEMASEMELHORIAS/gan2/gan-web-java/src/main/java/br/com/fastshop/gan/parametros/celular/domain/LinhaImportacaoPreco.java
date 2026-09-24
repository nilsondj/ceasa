package br.com.fastshop.gan.parametros.celular.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma linha já extraída do arquivo {@code precos_celular_*.txt} — o parsing do arquivo posicional
 * não é portado nesta versão (ver README). Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 2 —
 * Imp_PrecoCelPlanos()".
 */
public record LinhaImportacaoPreco(String tabelaVenda, String codigoProduto, String operadora, String codigoPlano,
                                    BigDecimal preco, LocalDate dataInicio, LocalDate dataFim,
                                    BigDecimal valorRebate, String ativo, String condicaoPagamento,
                                    String modalidade) {
}
