package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Núcleo confirmado dos efeitos de {@code Cancela_NF()} (`ganlib3.prg:10464`, ~5.800 linhas) sobre
 * uma nota de venda: marca o cancelamento no cabeçalho e prepara o evento de comunicação à SEFAZ.
 * Ver docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, seção "O que é revertido
 * no sistema quando uma NF de saída é cancelada".
 *
 * <p><b>Correção estrutural deliberada (achado 🔴 confirmado em produção, `RITM0044085`)</b>: o
 * legado marca {@code FRSAID->SCANC} e dispara o envio do evento SEFAZ como **duas operações
 * desacopladas** — a ponto de gerar, em produção, notas canceladas localmente sem o evento
 * correspondente em `FR_NFE`, exigindo um job de reconciliação dedicado
 * (`revisor_nfe.prg`, ver {@code ReconciliacaoCancelamentoOrfaoService}). A própria Fase 2
 * recomenda que a reescrita torne essa janela impossível em vez de replicar o padrão "cancelar
 * local + job de correção". Este serviço atualiza {@link NotaFiscalSaida#isCancelada()} e o
 * registro de {@link FrNfe} correspondente **na mesma transação** — a fonte da dessincronização
 * (dois `UPDATE`/commits independentes em pontos distintos do código) deixa de existir por
 * construção.
 *
 * <p><b>Fora desta versão</b> (ver README): os demais efeitos de {@code Cancela_NF} — reversão de
 * estoque (lançamento inverso em `EMOVIMTO`), reversão financeira (`TCREC`), liberação de
 * hexadecimais/fichas técnicas, trocas (`FTROCAS`), comissões e integração WMS/SAP — a própria
 * Fase 2 não cobriu a função inteira linha a linha (~50 subsistemas tocados) e recomenda
 * levantamento dedicado antes de uma reimplementação completa. A montagem/envio real do XML
 * {@code <cancNFe>} (`Gera_Nfe_Cancelamento`) também não é portada — apenas os campos de controle
 * que sinalizam que o envio deve ocorrer.
 */
@Service
public class CancelamentoNotaFiscalSaidaService {

    private static final int TAMANHO_MINIMO_JUSTIFICATIVA = 15;

    /**
     * @throws RegraNegocioException se a justificativa tiver menos de 15 caracteres
     *         (equivalente a {@code tela_motivo_cancela_nfe()}, `ganlib3.prg:28658-28695`) — a
     *         validação de consistência ({@code ConsistenciaCancelamentoSaidaService}) deve ter
     *         sido chamada e aprovada **antes** deste método
     */
    @Transactional
    public void cancelar(NotaFiscalSaida nota, FrNfe frNfe, String usuario, String justificativa) {
        if (justificativa == null || justificativa.trim().length() < TAMANHO_MINIMO_JUSTIFICATIVA) {
            throw new RegraNegocioException("Digitar no minimo 15 caracteres de mensagem");
        }

        nota.setCancelada(true);
        nota.setUsuarioCancelamento(usuario);
        nota.setDataSaida(null);

        frNfe.setJustificativaCancelamento(justificativa);
        frNfe.setMotivoCancelamento(justificativa);
        frNfe.setDataEnvioCancelamento(LocalDate.now());
        frNfe.setStatCanc("0");
    }
}
