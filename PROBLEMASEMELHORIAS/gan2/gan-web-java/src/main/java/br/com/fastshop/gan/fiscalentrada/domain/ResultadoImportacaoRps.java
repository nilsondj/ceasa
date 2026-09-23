package br.com.fastshop.gan.fiscalentrada.domain;

import java.time.LocalDate;

/**
 * Resultado do processamento de uma linha de RPS — ver {@code ImportacaoRpsService}.
 *
 * @param dispararCancelamento {@code true} quando a nota deve ser cancelada
 *                              ({@code CancNotaServ(...)}) como efeito colateral desta importação
 *                              — só ocorre se a nota ainda não estava cancelada antes
 * @param numeroNfse            valor a gravar em {@code FNFSERV->FNFE} (nota válida)
 * @param numeroNfseCancelamento valor a gravar em {@code FNFSERV->FNFE_CANC} (nota cancelada)
 * @param dataEmissaoNfse       valor a gravar em {@code FNFSERV->FDTEMISNFE}, só quando a nota é
 *                              válida (não cancelada)
 */
public record ResultadoImportacaoRps(
        boolean dispararCancelamento, Long numeroNfse, Long numeroNfseCancelamento, LocalDate dataEmissaoNfse
) {
}
