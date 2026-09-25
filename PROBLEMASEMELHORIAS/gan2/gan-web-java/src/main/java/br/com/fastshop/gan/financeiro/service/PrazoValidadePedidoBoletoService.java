package br.com.fastshop.gan.financeiro.service;

import org.springframework.stereotype.Service;

/**
 * Prazo de validade de um pedido pendente de pagamento por boleto antes de ser considerado
 * expirado — equivalente a {@code LifeTimePedido(cCpgto, cTabela, cCodCli, nPrazo)}
 * (`ganlib2.prg:75686`). Ver docs-claude/business-rules/07b-boletos-bancarios.md, seção 4.
 *
 * <p>Usada tanto por {@code procRetBoleto}/{@code BscPedBoleto} (decidir a mensagem de erro ao
 * não achar o pedido) quanto por {@code manbolbrad.prg} (decidir se permite vincular manualmente
 * um novo pedido a um boleto órfão) — nenhum dos dois chamadores foi portado nesta leva (dependem
 * do módulo PDV/Caixa, `05a`, ainda fora de escopo), mas a regra em si é autocontida e não
 * depende de {@code BOL_REGISTRO} nem de PDV/Caixa, por isso extraída independentemente.
 *
 * <p><b>Fora de escopo</b>: {@code FDataBoleto(cTabela)} (o "dia base" usado no ramo corporativo)
 * não foi lido pela Fase 2 — recebido aqui já resolvido pelo chamador
 * ({@code diasBaseTabelaBoletoCorporativo}).
 */
@Service
public class PrazoValidadePedidoBoletoService {

    private static final String CONDICAO_BOLETO = "BO";
    private static final String TABELA_61 = "61";
    private static final int PRAZO_PADRAO_DIAS = 6;
    private static final int PRAZO_TABELA_61_DIAS = 90;
    private static final int ACRESCIMO_CORPORATIVO_DIAS = 6;
    private static final int ACRESCIMO_PRAZO_EXPLICITO_DIAS = 5;

    /**
     * @param tabelaCorporativaComRegua       tabela de venda nas réguas {@code _BOL_VENC_CORP} ou
     *                                        {@code _TABCORP2}
     * @param diasBaseTabelaBoletoCorporativo {@code FDataBoleto(cTabela)} já resolvido — só usado
     *                                        no ramo corporativo PJ
     * @param prazoExplicito                  {@code nPrazo} recebido pelo chamador, ou
     *                                        {@code null}/{@code 0} quando não informado
     */
    public int calcularPrazoDias(String condicaoPagamento, String tabela, boolean tabelaCorporativaComRegua,
                                  boolean clientePessoaJuridica, Integer diasBaseTabelaBoletoCorporativo,
                                  Integer prazoExplicito) {
        if (!CONDICAO_BOLETO.equals(condicaoPagamento)) {
            return TABELA_61.equals(tabela) ? PRAZO_TABELA_61_DIAS : PRAZO_PADRAO_DIAS;
        }
        if (tabelaCorporativaComRegua && clientePessoaJuridica && diasBaseTabelaBoletoCorporativo != null) {
            return diasBaseTabelaBoletoCorporativo + ACRESCIMO_CORPORATIVO_DIAS;
        }
        if (prazoExplicito != null && prazoExplicito > 0) {
            return prazoExplicito + ACRESCIMO_PRAZO_EXPLICITO_DIAS;
        }
        return PRAZO_PADRAO_DIAS;
    }
}
