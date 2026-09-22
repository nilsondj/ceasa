package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.trocas.domain.AvaliacaoProduto;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code tr_regra_troca()} (`trocas.prg:20347-20654`) — a função central de
 * consistência que decide se uma ficha fica bloqueada, liberada com cobrança de taxa
 * administrativa/tributos, ou livre para aprovação. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Prazos e regras de elegibilidade",
 * "Regra residual").
 *
 * <p><b>Escopo desta primeira versão</b> — deliberadamente NÃO portado (ver README do módulo
 * e os achados 🟡/🔴 da Fase 2 que recomendam validação humana antes de fixar em código):
 * <ul>
 *   <li>Exceções por marca/categoria específica (celular com chip, HP/Compaq, TeleVendas
 *       Retira em Loja, Click &amp; Collect) — o legado codifica prazos e travas diferentes
 *       por essas categorias; aqui só o prazo padrão de defeito (7 dias) é aplicado.</li>
 *   <li>Regra de financiamento BNDES (condição de pagamento "DS", grupo Corporativo
 *       obrigatório) — tratada em {@code AprovacaoTrocaService}, não aqui.</li>
 *   <li>Regra de estorno automático via Pix (DMND0002137) e de "Operador Logístico Fast
 *       Shop" (DMND0001872) — mudanças de 2025/2026 ainda em curso no legado; não
 *       replicadas até confirmação do time de negócio sobre o comportamento definitivo.</li>
 * </ul>
 * Todos os prazos abaixo (7/15/30/45 dias) e o percentual/regra de "cortesia" NÃO incluem a
 * incerteza documentada sobre {@code SUPDIGCORT} (ver 04c-corte-servico-cortesia-digital.md) —
 * este serviço cobre só a ficha de troca em si.
 */
@Service
public class RegraElegibilidadeService {

    static final int PRAZO_ARREPENDIMENTO_DIAS = 7;
    static final int PRAZO_PADRAO_DIAS = 7;
    static final int PRAZO_15_DIAS = 15;
    static final int PRAZO_LISTA_CASAMENTO_LOJA_DIAS = 30;
    static final int PRAZO_LACRE_DIAS = 45;

    static final int MOTIVO_ARREPENDIMENTO_CDC49 = 1;
    static final int MOTIVO_CLIENTE_MUDOU_OPCAO = 2;
    static final int MOTIVO_ERRO_ENTREGA = 6;
    static final int MOTIVO_ERRO_VENDA = 7;
    static final int MOTIVO_AVARIA_ATO_RETIRADA = 34;

    private static final Set<Integer> MOTIVOS_PRAZO_7_DIAS =
            Set.of(MOTIVO_ARREPENDIMENTO_CDC49, MOTIVO_CLIENTE_MUDOU_OPCAO, MOTIVO_ERRO_ENTREGA, MOTIVO_ERRO_VENDA, 36, 38);

    private static final Set<Integer> MOTIVOS_ERRO_DO_LOJISTA =
            Set.of(MOTIVO_ERRO_ENTREGA, MOTIVO_ERRO_VENDA, MOTIVO_CLIENTE_MUDOU_OPCAO);

    private static final String OCORRENCIA_OPCAO_CLIENTE = "K9";
    private static final Set<String> OCORRENCIAS_PRAZO_15_DIAS = Set.of("A1", "E5", "V1", "B1", "B2", "B3", "B4");
    private static final Set<String> OCORRENCIAS_EXCECAO_LACRE_EMBALAGEM = Set.of("A1", "A6");

    /**
     * Reavalia a elegibilidade da ficha a partir do seu estado atual (tipo, subtipo, motivo,
     * ocorrência, avaliação física) e do prazo decorrido desde a entrega/expedição/emissão da
     * NF original ({@code diasBase}, equivalente à variável homônima em {@code trocas.prg}).
     *
     * <p>Não altera {@code troca} — quem chama decide se/como aplicar o resultado (ver
     * {@code TrocaService#avaliar}).
     */
    public ResultadoElegibilidade avaliar(Troca troca, long diasBase, ContextoAvaliacao ctx) {
        Objects.requireNonNull(troca, "troca");
        Objects.requireNonNull(ctx, "ctx");

        // 1. Notas FBA nunca podem ser canceladas por este módulo — trocas.prg:3804-3807 (DMND0002177).
        if (troca.isNotaFiscalFba() && troca.getTipo() == TipoFicha.CANCELAMENTO) {
            return bloqueado("Cancelamento bloqueado! Esta é uma nota fiscal FBA (Fulfillment by Amazon). "
                    + "Notas FBA não podem ser canceladas pelo módulo de trocas.");
        }

        // 2. Cancelamento só é permitido por arrependimento (CDC art. 49) — trocas.prg:20427.
        if (troca.getTipo() == TipoFicha.CANCELAMENTO
                && !Integer.valueOf(MOTIVO_ARREPENDIMENTO_CDC49).equals(troca.getMotivoCodigo())) {
            return bloqueado("Cancelamento permitido somente por motivo de Arrependimento (CDC Art. 49)");
        }

        // 3. Mercadoria não retirada pelo cliente (subtipo 9/10) — trocas.prg:20466-20474.
        SubtipoTroca subtipo = troca.getSubtipo();
        if (subtipo.mercadoriaNaoRetirada()) {
            if (!ctx.nfMesmoDia()) {
                return bloqueado("Mercadoria não retirada: só é permitido para nota fiscal do mesmo dia");
            }
            if (ctx.trocaParcial()) {
                return bloqueado("Mercadoria não retirada: não é permitida troca/cancelamento parcial");
            }
        }

        // 4. Cliente não pode ter usado o produto nos motivos de erro do lojista — trocas.prg:20434.
        if (contem(MOTIVOS_ERRO_DO_LOJISTA, troca.getMotivoCodigo()) && Boolean.TRUE.equals(troca.getAvaliacao().getUsado())) {
            return bloqueado("Cliente não pode ter usado o produto");
        }

        // 5. Arrependimento (CDC art. 49): prazo de 7 dias corridos — trocas.prg:20429 (art. 49 CDC).
        if (Integer.valueOf(MOTIVO_ARREPENDIMENTO_CDC49).equals(troca.getMotivoCodigo()) && diasBase > PRAZO_ARREPENDIMENTO_DIAS) {
            return bloqueado("Excedido o prazo de 7 dias para arrependimento (CDC Art. 49)");
        }

        // 6. Lista de Casamento — regras próprias, verificadas ANTES da regra genérica de 7 dias
        //    (item 8 abaixo): o motivo "Cliente mudou de opção" (2) é o mesmo usado
        //    genericamente, mas para Lista de Casamento o legado dá uma janela maior (30 dias
        //    na loja) e um bloqueio incondicional na coleta — trocas.prg:177-181. Se essas
        //    regras corressem depois da regra genérica de 7 dias, nunca seriam alcançadas.
        boolean motivoListaCasamento = Integer.valueOf(MOTIVO_CLIENTE_MUDOU_OPCAO).equals(troca.getMotivoCodigo());

        // 6a. Lista de Casamento com coleta: sempre bloqueada — trocas.prg:180-181.
        if (ctx.isListaCasamento() && subtipo.comColeta() && motivoListaCasamento) {
            return bloqueado("Troca opção com Coleta de Lista de Casamento não permitida");
        }

        // 6b. Lista de Casamento na loja: até 30 dias, só para produto retirado por convidados —
        //     trocas.prg:177-179. Regra própria, não passa pela avaliação física residual.
        if (ctx.isListaCasamento() && !subtipo.comColeta() && motivoListaCasamento) {
            if (!ctx.retiradoPorConvidados()) {
                return bloqueado("Troca de item de Lista de Casamento só é permitida para produtos retirados pelos convidados");
            }
            if (diasBase > PRAZO_LISTA_CASAMENTO_LOJA_DIAS) {
                return bloqueado("Excedido o prazo de 30 dias para troca de item de Lista de Casamento");
            }
            return liberado();
        }

        // 7. Motivos de prazo geral de 7 dias — trocas.prg:20460.
        if (contem(MOTIVOS_PRAZO_7_DIAS, troca.getMotivoCodigo()) && diasBase > PRAZO_PADRAO_DIAS) {
            return bloqueado("Troca permitida somente até 7 dias");
        }

        // 8. Prazo de 15 dias para defeito funcional/erro de entrega/desacordo com pedido, ou
        //    cancelamento com devolução de valor — trocas.prg:20415-20419.
        boolean cancelamentoComDevolucaoValor = troca.getTipo() == TipoFicha.CANCELAMENTO;
        if ((contem(OCORRENCIAS_PRAZO_15_DIAS, troca.getOcorrenciaCodigo()) || cancelamentoComDevolucaoValor)
                && diasBase > PRAZO_15_DIAS) {
            return bloqueado("Excedido o prazo de 15 dias para este motivo/ocorrência");
        }

        // 9. diasBase>45 + (Opção do Cliente OU Lista de Casamento) — trocas.prg:165-167.
        boolean motivoOpcaoCliente = OCORRENCIA_OPCAO_CLIENTE.equals(troca.getOcorrenciaCodigo());
        if (diasBase > PRAZO_LACRE_DIAS && (motivoOpcaoCliente || ctx.isListaCasamento())) {
            return bloqueado("Excedido o prazo de 45 dias (Opção do Cliente / Lista de Casamento)");
        }

        // 10. Avaliação física residual — só roda se o checklist já foi preenchido por
        //     completo; senão a ficha fica pendente (nenhum bloqueio definitivo ainda).
        AvaliacaoProduto avaliacao = troca.getAvaliacao();
        if (!avaliacao.isCompleta()) {
            return pendente();
        }

        if (ctx.produtoNoEstadoSemDefeitoConfirmado()) {
            return bloqueado("Produto \"no Estado\"/mostruário sem defeito confirmado não aceita troca");
        }
        if (Boolean.FALSE.equals(avaliacao.getCompleto())) {
            return bloqueado("Produto incompleto");
        }
        if (Boolean.TRUE.equals(avaliacao.getUsado())) {
            return bloqueado("Mau uso confirmado");
        }
        boolean avariaNoAtoDaRetirada = Integer.valueOf(MOTIVO_AVARIA_ATO_RETIRADA).equals(troca.getMotivoCodigo());
        if (Boolean.TRUE.equals(avaliacao.getAvariado()) && !avariaNoAtoDaRetirada) {
            return bloqueado("Produto avariado");
        }

        boolean semLacre = Boolean.FALSE.equals(avaliacao.getLacrado());
        boolean semEmbalagem = Boolean.FALSE.equals(avaliacao.getEmbalagemCompleta());
        boolean excecaoLacreEmbalagem = contem(OCORRENCIAS_EXCECAO_LACRE_EMBALAGEM, troca.getOcorrenciaCodigo())
                || ctx.linhaBranca() || ctx.notaTipoRu();

        if (diasBase > PRAZO_LACRE_DIAS) {
            if (semLacre) {
                return bloqueado("Produto Aberto com mais de 45 dias");
            }
            return new ResultadoElegibilidade(StatusFicha.LACRADO_MAIS_45_DIAS, null);
        }
        if (semLacre && !excecaoLacreEmbalagem) {
            return new ResultadoElegibilidade(StatusFicha.ABERTO, null);
        }
        if (semEmbalagem && !excecaoLacreEmbalagem) {
            return new ResultadoElegibilidade(StatusFicha.SEM_EMBALAGEM, null);
        }

        return liberado();
    }

    private ResultadoElegibilidade bloqueado(String motivo) {
        return new ResultadoElegibilidade(StatusFicha.BLOQUEADA, motivo);
    }

    private ResultadoElegibilidade pendente() {
        return new ResultadoElegibilidade(StatusFicha.EM_PROCESSO, null);
    }

    private ResultadoElegibilidade liberado() {
        return new ResultadoElegibilidade(StatusFicha.EM_PROCESSO, null);
    }

    /** {@link Set#of} rejeita {@code contains(null)} com {@link NullPointerException} — motivo/
     *  ocorrência frequentemente vêm nulos numa ficha recém-aberta, então todo teste de
     *  pertencimento neste serviço passa por aqui em vez de chamar {@code Set.contains} direto. */
    private static <T> boolean contem(Set<T> conjunto, T valor) {
        return valor != null && conjunto.contains(valor);
    }
}
