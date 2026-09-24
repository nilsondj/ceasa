package br.com.fastshop.gan.rh.ponto.domain;

import java.time.LocalDate;

/**
 * Uma linha já extraída do arquivo {@code pt*.txt} do terminal TAC — o parser do layout
 * posicional do arquivo não é portado nesta versão (ver README); esta reescrita assume que quem
 * chama {@code ImportacaoMarcacaoService} já extraiu os campos. Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.3.
 *
 * @param operacao "I" (insert), "U" (update) ou "D" (delete)
 */
public record LinhaMarcacaoImportada(String operacao, String cracha, LocalDate data, Integer hora, String tipo) {
}
