package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * @param deveContabilizar    {@code true} se {@code contabiliza("V", chave)} deve ser chamada
 * @param deveContabilizarAvp {@code true} se o adiantamento (AVP) do cartão POSA também deve ser
 *                             contabilizado
 * @param novoStatus           {@code null} se o status não muda; senão o novo valor de
 *                             {@code FNFSERV->FSTATUS}
 */
public record ResultadoContabilizacaoNfse(boolean deveContabilizar, boolean deveContabilizarAvp, String novoStatus) {
}
