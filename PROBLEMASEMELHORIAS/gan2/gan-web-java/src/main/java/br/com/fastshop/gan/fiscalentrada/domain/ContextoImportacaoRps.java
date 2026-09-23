package br.com.fastshop.gan.fiscalentrada.domain;

import java.time.LocalDate;

/**
 * Entrada do processamento de uma linha de detalhe do arquivo de retorno de RPS/NFS-e —
 * equivalente ao corpo de {@code NFEImportaSaoPaulo()} (e demais prefeituras, mesmo padrão)
 * (`manut_rps.prg:840-1128`). Ver {@code ImportacaoRpsService}.
 *
 * <p><b>Fora de escopo</b>: o parser de layout posicional específico de cada prefeitura (São
 * Paulo/Barueri/Rio de Janeiro/Taboão da Serra/Votorantim) não é portado — quem chama já entrega
 * os campos extraídos da linha, independente do formato de origem.
 *
 * @param inscricaoMunicipalPrestadorEncontrada {@code true} se a filial foi localizada pela
 *                                               Inscrição Municipal do prestador em
 *                                               {@code GANEMP->GINSC_M}
 * @param rpsEncontrado         {@code true} se o RPS de origem foi localizado em {@code FNFSERV}
 * @param situacaoNota          {@link SituacaoNotaImportada#CANCELADA} quando a prefeitura
 *                               informa a nota como cancelada
 * @param numeroNfse            {@code NFEIMPORTA->NNFE} — reaproveitado tanto para o número da
 *                               NFS-e válida quanto, quando cancelada, para o número gravado em
 *                               {@code FNFSERV->FNFE_CANC} (achado da Fase 2, confirmado por
 *                               leitura direta)
 * @param dataNfse               {@code NFEIMPORTA->NDATA}
 * @param notaJaCanceladaAntes  estado atual de {@code FNFSERV->FCANCEL} antes deste processamento
 */
public record ContextoImportacaoRps(
        boolean inscricaoMunicipalPrestadorEncontrada,
        boolean rpsEncontrado,
        SituacaoNotaImportada situacaoNota,
        long numeroNfse,
        LocalDate dataNfse,
        boolean notaJaCanceladaAntes
) {
}
