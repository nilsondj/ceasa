package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoContabilizacaoNfse;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoContabilizacaoNfse;
import org.springframework.stereotype.Service;

/**
 * Contabilização e mudança de status pós-importação de RPS/NFS-e — equivalente a
 * {@code NFEContabiliza()} (`manut_rps.prg:2013-2052`). Ver
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 2.4.
 *
 * <p><b>Nota de escopo</b>: esta avaliação assume que é chamada uma única vez, logo após a
 * importação de um arquivo específico (o legado filtra {@code WHERE narquivo = ?}) — não é uma
 * verificação idempotente de "estado geral da nota" reaplicável a qualquer momento; rodá-la de
 * novo sobre uma nota já contabilizada e cancelada dispararia nova contabilização
 * (comportamento também presente no legado, marcado como {@code [INFERÊNCIA]} de estorno contábil
 * na Fase 2, não confirmado).
 *
 * <p><b>Fora de escopo</b>: não há transação amarrando esta avaliação à gravação de
 * {@code NFEIMPORTA}/{@code FNFSERV} anterior — em caso de falha aqui, os dados já gravados pela
 * importação não são desfeitos, exatamente como no legado (achado da Fase 2, ver decisão de
 * design no README).
 */
@Service
public class NfseContabilizacaoService {

    private static final String STATUS_AGUARDANDO_ENVIO_CANCELAMENTO = "6";
    private static final String STATUS_ORIGEM_TRANSICAO = "4";

    public ResultadoContabilizacaoNfse avaliar(ContextoContabilizacaoNfse ctx) {
        boolean temNfeOuCancelamento = ctx.numeroNfse() > 0 || ctx.numeroNfseCancelamento() > 0;

        boolean deveContabilizar = (!ctx.flagContabilizado() && temNfeOuCancelamento)
                || (ctx.flagContabilizado() && ctx.numeroNfseCancelamento() > 0);

        boolean deveContabilizarAvp = deveContabilizar && ctx.cartaoPosa();

        String novoStatus = null;
        boolean semCancelamentoAindaRegistrado = ctx.numeroNfseCancelamento() <= 0;
        if (STATUS_ORIGEM_TRANSICAO.equals(ctx.statusAtual()) && ctx.numeroNfse() > 0 && semCancelamentoAindaRegistrado) {
            novoStatus = STATUS_AGUARDANDO_ENVIO_CANCELAMENTO;
        }

        return new ResultadoContabilizacaoNfse(deveContabilizar, deveContabilizarAvp, novoStatus);
    }
}
