package br.com.fastshop.gan.parametros.celular.domain;

import java.math.BigDecimal;

/**
 * Uma linha já extraída do arquivo {@code cad_plano_celular_*.txt} — o parsing do arquivo
 * posicional/CSV não é portado nesta versão (ver README). Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 1 — Imp_Planos()".
 */
public record LinhaImportacaoPlano(String operadora, String codigoPlano, String planoAtivo, String tipoPlano,
                                    String tecel, String modalidade, BigDecimal valorPlano) {
}
