package br.com.fastshop.gan.cadastros.service;

import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.domain.StatusCadastro;
import br.com.fastshop.gan.cadastros.exception.PessoaBloqueadaException;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Consolida os quatro mecanismos de bloqueio de crédito/venda que, no sistema legado, eram
 * independentes entre si (ver docs-claude/business-rules/00-cadastros-indice.md, achado 🟡, e
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md, seções "Bloqueio de Crédito",
 * "Bloqueio de Venda/Faturamento em Operação Interestadual" e "Bloqueio por Condição de
 * Pagamento"):
 *
 * <ol>
 *   <li>Bloqueio manual — legado: {@code bloqueia_cliente.prg}/{@code desbloqueia_cliente.prg},
 *       campo {@code SCADGER.RBLOQ}.</li>
 *   <li>Bloqueio automático por inadimplência — legado: {@code credito.prg}
 *       (recálculo em lote), campo {@code RBLOQ_PG}.</li>
 *   <li>Bloqueio por reavaliação SPC/Serasa — legado: campo {@code RBLOQM}.</li>
 *   <li>Bloqueio de operação interestadual — legado: {@code BloqVendaInterest}/
 *       {@code BloqFatInterest}/{@code BloqCliInterest} em {@code ganlib4.prg}.</li>
 * </ol>
 *
 * <p><b>Decisão de design que precisa de validação do time de negócio antes de produção:</b>
 * o legado permitia que esses quatro estados coexistissem de forma independente (ex.: cliente
 * bloqueado manualmente E com pendência de crédito ao mesmo tempo). Esta reescrita guarda um
 * único {@link StatusCadastro} por {@link Pessoa}, com uma ordem de precedência explícita
 * definida em {@link #PRIORIDADE}: um processo automático (crédito/SPC/interestadual) nunca
 * sobrescreve nem remove um bloqueio manual — só o próprio bloqueio/desbloqueio manual faz isso.
 * Entre os bloqueios automáticos, o mais recentemente aplicado prevalece. Se a operação real
 * precisar rastrear múltiplos motivos de bloqueio simultâneos, este design precisa mudar para
 * um relacionamento 1:N (Pessoa → List&lt;Bloqueio&gt;) antes de ir para produção.
 *
 * <p><b>Auditoria (LOG_CLI)</b>: toda mudança efetiva de {@link StatusCadastro} é registrada via
 * {@link LogAlteracaoClienteService#registrarSeMudou}, que só grava quando o valor realmente
 * muda e é chamado <em>depois</em> da mutação em memória — ver as duas correções deliberadas
 * documentadas na Javadoc daquele serviço (achados 🔴/🟡 da Fase 2, `ToggleCustomerBlock`).
 */
@Service
public class CreditoService {

    private static final String ORIGEM_LOG_BLOQUEIO = "BLOQUEIO_DESBLOQUEIO";
    private static final String CAMPO_LOG_STATUS_CADASTRO = "statusCadastro";
    private static final String USUARIO_PROCESSO_AUTOMATICO = "SISTEMA";

    private static final Map<StatusCadastro, Integer> PRIORIDADE = Map.of(
            StatusCadastro.ATIVO, 0,
            StatusCadastro.BLOQUEADO_OPERACAO_INTERESTADUAL, 1,
            StatusCadastro.BLOQUEADO_CREDITO, 2,
            StatusCadastro.BLOQUEADO_SPC_SERASA, 3,
            StatusCadastro.BLOQUEADO_MANUAL, 4
    );

    private final LogAlteracaoClienteService logAlteracaoClienteService;

    public CreditoService(LogAlteracaoClienteService logAlteracaoClienteService) {
        this.logAlteracaoClienteService = logAlteracaoClienteService;
    }

    /**
     * Bloqueio manual (legado: {@code bloqueia_cliente.prg}). Sempre vence qualquer outro
     * estado — só {@link #desbloquearManualmente} reverte.
     */
    public void bloquearManualmente(Pessoa pessoa, String motivo, String usuarioResponsavel) {
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Motivo do bloqueio manual é obrigatório");
        }
        StatusCadastro anterior = pessoa.getStatusCadastro();
        pessoa.setStatusCadastro(StatusCadastro.BLOQUEADO_MANUAL);
        pessoa.setMotivoBloqueio(motivo + " (bloqueado manualmente por " + usuarioResponsavel + ")");
        registrarLogStatus(pessoa, anterior, usuarioResponsavel);
    }

    /**
     * Desbloqueio manual (legado: {@code desbloqueia_cliente.prg}).
     *
     * <p>Diferente do legado — onde o desbloqueio manual <b>nunca revertia
     * {@code SCADGER.RSTATUS}</b>, deixando o cadastro num estado inconsistente (achado 🟡 da
     * Fase 2) — aqui o desbloqueio manual sempre volta o cadastro para {@code ATIVO}. Se havia
     * também uma pendência de crédito/SPC por trás do bloqueio manual, ela precisa ser
     * reavaliada separadamente (ver {@link #recalcularBloqueioPorInadimplencia} /
     * {@link #atualizarStatusSpcSerasa}) — não presuma que desbloquear manualmente também
     * quita a dívida ou a pendência de Serasa.
     */
    public void desbloquearManualmente(Pessoa pessoa, String usuarioResponsavel) {
        StatusCadastro anterior = pessoa.getStatusCadastro();
        pessoa.setStatusCadastro(StatusCadastro.ATIVO);
        pessoa.setMotivoBloqueio(null);
        registrarLogStatus(pessoa, anterior, usuarioResponsavel);
    }

    /**
     * Bloqueio automático por inadimplência (legado: {@code credito.prg}, rotina batch de
     * recálculo de crédito). Não sobrescreve um bloqueio manual já ativo.
     */
    public void recalcularBloqueioPorInadimplencia(Pessoa pessoa, boolean temTitulosVencidos) {
        aplicarOuLiberarBloqueioAutomatico(pessoa, temTitulosVencidos,
                StatusCadastro.BLOQUEADO_CREDITO, "Bloqueado por inadimplência (recálculo automático de crédito)");
    }

    /** Bloqueio por reavaliação SPC/Serasa (legado: campo {@code RBLOQM}). */
    public void atualizarStatusSpcSerasa(Pessoa pessoa, boolean negativado) {
        aplicarOuLiberarBloqueioAutomatico(pessoa, negativado,
                StatusCadastro.BLOQUEADO_SPC_SERASA, "Bloqueado por negativação SPC/Serasa");
    }

    /**
     * Verifica bloqueio de operação interestadual (legado: {@code BloqVendaInterest} e
     * correlatas em {@code ganlib4.prg}). Diferente dos outros três, este bloqueio no legado
     * era avaliado apenas no momento da venda/faturamento, não persistido — mantido assim
     * aqui: é uma checagem, não um estado gravado.
     *
     * @throws PessoaBloqueadaException se a operação interestadual não for permitida para esta pessoa
     */
    public void verificarBloqueioOperacaoInterestadual(Pessoa pessoa, String ufOrigem, String ufDestino,
                                                         boolean permiteOperacaoInterestadual) {
        boolean operacaoInterestadual = ufOrigem != null && !ufOrigem.equalsIgnoreCase(ufDestino);
        if (operacaoInterestadual && !permiteOperacaoInterestadual) {
            throw new PessoaBloqueadaException(pessoa.getCodigo(), StatusCadastro.BLOQUEADO_OPERACAO_INTERESTADUAL,
                    "Cadastro não habilitado para operação interestadual (" + ufOrigem + " -> " + ufDestino + ")");
        }
    }

    /**
     * Confere se a pessoa pode ser usada numa operação de venda/faturamento — equivalente ao
     * conjunto de checagens de bloqueio espalhadas em {@code caixa_lib.prg} antes de fechar uma
     * venda.
     *
     * @throws PessoaBloqueadaException se houver qualquer bloqueio ativo
     */
    public void verificarPodeVender(Pessoa pessoa) {
        if (pessoa.getStatusCadastro() != StatusCadastro.ATIVO) {
            throw new PessoaBloqueadaException(pessoa.getCodigo(), pessoa.getStatusCadastro(),
                    pessoa.getMotivoBloqueio() != null ? pessoa.getMotivoBloqueio() : "Cadastro bloqueado");
        }
    }

    private void aplicarOuLiberarBloqueioAutomatico(Pessoa pessoa, boolean condicaoDeBloqueio,
                                                      StatusCadastro statusDoBloqueio, String motivoPadrao) {
        StatusCadastro atual = pessoa.getStatusCadastro();

        if (condicaoDeBloqueio) {
            // Não sobrescreve bloqueio manual — só um processo manual libera um bloqueio manual.
            if (PRIORIDADE.get(statusDoBloqueio) >= PRIORIDADE.get(atual)) {
                pessoa.setStatusCadastro(statusDoBloqueio);
                pessoa.setMotivoBloqueio(motivoPadrao);
                registrarLogStatus(pessoa, atual, USUARIO_PROCESSO_AUTOMATICO);
            }
            return;
        }

        // Condição de bloqueio não existe (mais): só libera se o motivo atual for ESTE mesmo
        // bloqueio automático — nunca libera um bloqueio manual nem um bloqueio de outro tipo.
        if (atual == statusDoBloqueio) {
            pessoa.setStatusCadastro(StatusCadastro.ATIVO);
            pessoa.setMotivoBloqueio(null);
            registrarLogStatus(pessoa, atual, USUARIO_PROCESSO_AUTOMATICO);
        }
    }

    private void registrarLogStatus(Pessoa pessoa, StatusCadastro anterior, String usuario) {
        logAlteracaoClienteService.registrarSeMudou(pessoa.getCodigo(), CAMPO_LOG_STATUS_CADASTRO,
                anterior.name(), pessoa.getStatusCadastro().name(), usuario, ORIGEM_LOG_BLOQUEIO);
    }
}
