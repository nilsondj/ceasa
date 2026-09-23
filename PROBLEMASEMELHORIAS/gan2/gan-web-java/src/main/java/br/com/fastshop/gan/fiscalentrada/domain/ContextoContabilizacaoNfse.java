package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Entrada da avaliação de contabilização pós-importação de RPS/NFS-e — equivalente ao estado de
 * {@code FNFSERV} consultado por {@code NFEContabiliza()} (`manut_rps.prg:2013-2052`). Ver
 * {@code NfseContabilizacaoService}.
 *
 * @param flagContabilizado {@code FNFSERV->FFLAGCTB == "1"}
 * @param numeroNfse         {@code FNFSERV->FNFE} (0 = não preenchido)
 * @param numeroNfseCancelamento {@code FNFSERV->FNFE_CANC} (0 = não preenchido)
 * @param statusAtual        {@code FNFSERV->FSTATUS}
 * @param cartaoPosa         {@code true} quando o subcódigo da forma de pagamento é {@code "K"}
 *                            (cartão POSA), disparando também a contabilização do AVP
 */
public record ContextoContabilizacaoNfse(
        boolean flagContabilizado, long numeroNfse, long numeroNfseCancelamento, String statusAtual,
        boolean cartaoPosa
) {
}
