package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import org.springframework.stereotype.Service;

/**
 * Detecta cancelamentos "órfãos" — nota marcada como cancelada sem o evento de cancelamento
 * correspondente registrado em {@link FrNfe} — equivalente à detecção de {@code revisor_nfe.prg}
 * (`revisor_nfe.prg:108-123`, referência de produção {@code RITM0044085}). Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, seção "Detecta cancelamentos
 * órfãos".
 *
 * <p><b>Rede de segurança, não a correção principal</b>: como {@link CancelamentoNotaFiscalSaidaService}
 * já atualiza {@code NotaFiscalSaida} e {@code FrNfe} na mesma transação, esta janela de
 * dessincronização deixa de existir para cancelamentos feitos por esta reescrita. Este serviço
 * existe para dois cenários que continuam legítimos mesmo com a correção estrutural: dados
 * históricos migrados do legado (onde a dessincronização já aconteceu antes da migração) e falha
 * genuinamente externa do integrador SEFAZ (Neogrid/NDDigital) depois do commit local — cenário em
 * que a transação local já terminou com sucesso e a falha é de um sistema fora do controle
 * transacional do GAN.
 *
 * <p>Apenas detecta — o reenvio do evento de cancelamento ({@code Gera_Nfe(...,
 * nTPNFE_CANCELAMENTO, ...)}) não é portado nesta versão (motor de geração/transmissão de XML
 * fiscal fora de escopo, ver README).
 */
@Service
public class ReconciliacaoCancelamentoOrfaoService {

    private static final int TAMANHO_MINIMO_JUSTIFICATIVA = 15;

    /**
     * @return {@code true} quando a nota está marcada como cancelada localmente mas o registro de
     *         controle não confirma o evento (sem {@code statCanc}, justificativa curta demais, e
     *         sem inutilização em andamento)
     */
    public boolean ehCancelamentoOrfao(NotaFiscalSaida nota, FrNfe frNfe) {
        if (!nota.isCancelada()) {
            return false;
        }
        if (frNfe == null) {
            return true;
        }
        boolean statCancAusente = frNfe.getStatCanc() == null || frNfe.getStatCanc().isBlank();
        boolean justificativaCurta = frNfe.getJustificativaCancelamento() == null
                || frNfe.getJustificativaCancelamento().length() < TAMANHO_MINIMO_JUSTIFICATIVA;
        boolean semInutilizacaoEmAndamento = frNfe.getStatInut() == null || frNfe.getStatInut().isBlank();

        return (statCancAusente || justificativaCurta) && semInutilizacaoEmAndamento;
    }
}
