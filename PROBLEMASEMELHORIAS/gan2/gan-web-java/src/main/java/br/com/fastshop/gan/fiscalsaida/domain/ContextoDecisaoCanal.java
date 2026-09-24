package br.com.fastshop.gan.fiscalsaida.domain;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import java.math.BigDecimal;

/**
 * Entrada de {@code DecisaoCanalEmissaoService} — equivalente ao estado consultado por
 * {@code Gera_PKNota_Cx}/{@code PodeEmitirCupom}/{@code DeveEmitirNFe}
 * (`caixa_lib.prg:18116-19398,25505-25572,40376-40423`). Ver
 * docs-claude/business-rules/02a-emissao-nfe-venda.md, "Decisão do tipo de documento fiscal a
 * emitir".
 *
 * @param tipoPessoa                  tipo do cliente do cupom/nota
 * @param filialTemNfce/Sat/Mfe/EcfLegado configuração de canal ativo por filial
 * @param mfeEmContingencia           {@code NFCE_ConsultaContingencia} — MFE em modo de
 *                                    contingência NFC-e hoje
 * @param filialCdComBalcao           régua {@code _filsocd}/{@code _filcd} — CD que também vende
 *                                    no balcão
 * @param contribuinte                já resolvido via {@code IsContribuinteService}
 * @param pafForcado                  cliente marcado como "PAF forçado"
 * @param filialUltraFastSemPdvFiscal régua {@code _EXCFILIALULTRAFAST}/sem ECF-NFC-e-SAT-MFE ativo
 * @param filialEcommerce             filial 75/76/77 ({@code [INFERÊNCIA]})
 * @param condicaoPagamentoVlOuBb     condição de pagamento {@code "VL"} ou {@code "BB"}
 * @param filialCdComEntregaFutura    filial em {@code _filcd} e a venda não é retirada em loja
 * @param celularPosPagoVinculado     pedido tem celular pós-pago vinculado
 * @param cpfCnpjIdentificado         consumidor identificado no cupom
 * @param filialSaoPaulo              régua {@code _filsp} — só relevante para ECF legado
 * @param valorVenda                  valor total da venda
 */
public record ContextoDecisaoCanal(
        TipoPessoa tipoPessoa,
        boolean filialTemNfce,
        boolean filialTemSat,
        boolean filialTemMfe,
        boolean filialTemEcfLegado,
        boolean mfeEmContingencia,
        boolean filialCdComBalcao,
        boolean contribuinte,
        boolean pafForcado,
        boolean filialUltraFastSemPdvFiscal,
        boolean filialEcommerce,
        boolean condicaoPagamentoVlOuBb,
        boolean filialCdComEntregaFutura,
        boolean celularPosPagoVinculado,
        boolean cpfCnpjIdentificado,
        boolean filialSaoPaulo,
        BigDecimal valorVenda
) {
}
