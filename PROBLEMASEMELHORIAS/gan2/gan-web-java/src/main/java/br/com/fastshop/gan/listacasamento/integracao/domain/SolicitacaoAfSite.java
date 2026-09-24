package br.com.fastshop.gan.listacasamento.integracao.domain;

/**
 * Representa um item pendente lido de {@code fastservice.wslc_af_itens}/{@code wslc_af_cabecalho}
 * (schema do próprio site, fora deste sistema) por {@code CapturaAF()} (`internet.prg:5249-5576`).
 * Ver docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 3.
 *
 * <p>Não é uma entidade persistida por este sistema — o outbox é do lado do site; este registro é
 * apenas o payload de entrada que {@code CapturaAfService} consome. O código do site não faz parte
 * deste repositório, então nenhuma tabela é mapeada aqui.
 *
 * @param origem {@code cOrigem} recebido de {@code aforigin} — ver
 *        {@link RegistroStatusAf} sobre a divergência "S" vs. "E" documentada na Fase 2.
 * @param remessaAtivaNaoCancelada {@code true} quando já existe {@code NNFREM} preenchido na lista
 *        associada e a remessa não está cancelada nem já entregue — pré-computado pelo chamador, já
 *        que o status de cancelamento/entrega de remessa pertence ao módulo de Estoque/Logística, não
 *        a este.
 */
public record SolicitacaoAfSite(String codigoListaSite, String codigoProdutoSite, Integer sequencia,
                                 String origem, Long idAfSite, boolean remessaAtivaNaoCancelada) {
}
