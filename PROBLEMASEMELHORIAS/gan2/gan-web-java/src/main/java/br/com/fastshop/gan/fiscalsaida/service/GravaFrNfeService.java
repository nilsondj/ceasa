package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.StatusFrNfe;
import org.springframework.stereotype.Service;

/**
 * Grava/atualiza o registro de controle {@code FR_NFE} — equivalente a {@code GravaFR_Nfe()}
 * (`ganlib3.prg:25678-25778`). Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, seção "Regra de proteção
 * contra sobrescrita de status já autorizado".
 *
 * <p><b>Replica a correção de bug de corrida mais recente do legado</b> (comentário datado de
 * 01/09/2026, não um achado antigo): se {@code FR_NFE->STATUS} já é {@code AUTORIZADA}, um reenvio
 * tardio (ex. resposta de contingência chegando depois da autorização normal) **não sobrescreve**
 * o status vigente. Esta reescrita replica exatamente esse comportamento já corrigido no legado —
 * não a versão anterior do bug.
 */
@Service
public class GravaFrNfeService {

    /**
     * @param novoStatus  o status recebido do evento (emissão/reenvio); ignorado se o registro já
     *                    estiver {@link StatusFrNfe#AUTORIZADA}
     * @return {@code true} se o status foi de fato atualizado; {@code false} se foi ignorado por
     *         já estar autorizado (equivalente ao log {@code "REENVIO NF JÁ AUTORIZADA"})
     */
    public boolean atualizarStatus(FrNfe frNfe, StatusFrNfe novoStatus) {
        if (frNfe.getStatus() == StatusFrNfe.AUTORIZADA) {
            return false;
        }
        frNfe.setStatus(novoStatus);
        return true;
    }

    /**
     * Emissão (tipo de arquivo 1) — ao reemitir, qualquer marcação de cancelamento/inutilização
     * pendente anterior é limpa (`ganlib3.prg:25730-25743`).
     */
    public void prepararParaEmissao(FrNfe frNfe, StatusFrNfe novoStatus) {
        atualizarStatus(frNfe, novoStatus);
        frNfe.setStatCanc(null);
        frNfe.setStatInut(null);
        frNfe.setDataEnvioCancelamento(null);
        frNfe.setDataEnvioInutilizacao(null);
    }
}
