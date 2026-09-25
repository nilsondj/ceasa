package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * O layout de posição fixa de {@code FSAPCTB->REFERENCIA} — equivalente aos {@code SubStr()} de
 * `atualizabasectb.prg:69-77`. Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 2.3.
 *
 * @param prefixo         posições 1-2: {@code "NS"} (Saída), {@code "NE"} (Entrada), ou código de
 *                        serviço
 * @param empresa         posição 3
 * @param filial          posições 4-5
 * @param numeroDocumento posições 6-11
 * @param serie           posições 12-13
 */
public record ReferenciaSapDecodificada(String prefixo, String empresa, String filial,
                                          String numeroDocumento, String serie) {
}
