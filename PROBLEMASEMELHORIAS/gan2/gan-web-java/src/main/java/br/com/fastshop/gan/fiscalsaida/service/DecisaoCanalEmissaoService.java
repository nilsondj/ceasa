package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.CanalEmissaoFiscal;
import br.com.fastshop.gan.fiscalsaida.domain.ContextoDecisaoCanal;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoDecisaoCanal;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Decide entre cupom fiscal eletrônico (NFC-e/SAT/MFE/ECF) e nota fiscal completa — equivalente a
 * {@code Gera_PKNota_Cx}/{@code DeveEmitirNFe}/{@code PodeEmitirCupom}
 * (`caixa_lib.prg:18116-19398,25505-25572,40376-40423`). Ver
 * docs-claude/business-rules/02a-emissao-nfe-venda.md, "Decisão do tipo de documento fiscal a
 * emitir".
 *
 * <p>Limites de valor são configuráveis (default = valores literais do legado citados na Fase 2:
 * R$ 10.000 para todos os canais eletrônicos, exceto NFC-e com identificação, cujo limite é o
 * maior entre R$ 10.000 e a régua {@code _VALOR_LIM_VDA_NFCE} — aqui, o valor configurável já
 * substitui essa régua diretamente).
 */
@Service
public class DecisaoCanalEmissaoService {

    private static final BigDecimal LIMITE_PADRAO = new BigDecimal("10000");

    private final BigDecimal limiteNfceSemIdentificacao;
    private final BigDecimal limiteNfceComIdentificacao;
    private final BigDecimal limiteSatMfe;
    private final BigDecimal limiteEcfLegado;

    public DecisaoCanalEmissaoService(
            @Value("${gan.fiscal-saida.limite-nfce-sem-identificacao:10000}") BigDecimal limiteNfceSemIdentificacao,
            @Value("${gan.fiscal-saida.limite-nfce-com-identificacao:10000}") BigDecimal limiteNfceComIdentificacao,
            @Value("${gan.fiscal-saida.limite-sat-mfe:10000}") BigDecimal limiteSatMfe,
            @Value("${gan.fiscal-saida.limite-ecf-legado:10000}") BigDecimal limiteEcfLegado) {
        this.limiteNfceSemIdentificacao = limiteNfceSemIdentificacao;
        this.limiteNfceComIdentificacao = limiteNfceComIdentificacao.max(LIMITE_PADRAO);
        this.limiteSatMfe = limiteSatMfe;
        this.limiteEcfLegado = limiteEcfLegado;
    }

    /**
     * @throws RegraNegocioException se o valor da venda exceder o limite legal do canal
     *         eletrônico escolhido (mensagens literais do legado)
     */
    public ResultadoDecisaoCanal decidir(ContextoDecisaoCanal ctx) {
        if (ctx.tipoPessoa() == TipoPessoa.JURIDICA) {
            return ResultadoDecisaoCanal.criarNfeCompleta("Cliente Pessoa Juridica emite nota direto");
        }
        if (ctx.filialCdComBalcao() && (ctx.tipoPessoa() == TipoPessoa.FISICA || !ctx.contribuinte() || ctx.pafForcado())) {
            return ResultadoDecisaoCanal.criarNfeCompleta(
                    "Filial CD com balcao: PF, PJ nao-contribuinte ou PAF forcado emite nota completa");
        }
        if (ctx.filialUltraFastSemPdvFiscal()) {
            return ResultadoDecisaoCanal.criarNfeCompleta("Ultra Fast/30min sem PDV fiscal ativo");
        }
        if (deveEmitirNFe(ctx)) {
            return ResultadoDecisaoCanal.criarNfeCompleta(
                    "DeveEmitirNFe: filial e-commerce, condicao VL/BB, CD com entrega futura ou celular pos-pago vinculado");
        }

        CanalEmissaoFiscal canal = escolherCanalEletronico(ctx);
        if (canal == null) {
            return ResultadoDecisaoCanal.criarNfeCompleta("Nenhum canal eletronico ativo para a filial");
        }
        validarLimiteValor(canal, ctx);
        return ResultadoDecisaoCanal.criarCupom(canal);
    }

    /** {@code DeveEmitirNFe(cChavePed)} (`caixa_lib.prg:25505-25572`). */
    private boolean deveEmitirNFe(ContextoDecisaoCanal ctx) {
        return ctx.filialEcommerce() || ctx.condicaoPagamentoVlOuBb()
                || ctx.filialCdComEntregaFutura() || ctx.celularPosPagoVinculado();
    }

    /**
     * Ordem de prioridade: NFC-e → SAT → MFE (com contingência NFC-e, `NFCE_ConsultaContingencia`
     * — emite NFC-e "manual" em vez do MFE) → MFE puro → ECF legado.
     */
    private CanalEmissaoFiscal escolherCanalEletronico(ContextoDecisaoCanal ctx) {
        if (ctx.filialTemNfce()) {
            return CanalEmissaoFiscal.NFCE;
        }
        if (ctx.filialTemSat()) {
            return CanalEmissaoFiscal.SAT;
        }
        if (ctx.filialTemMfe()) {
            return ctx.mfeEmContingencia() ? CanalEmissaoFiscal.NFCE : CanalEmissaoFiscal.MFE;
        }
        if (ctx.filialTemEcfLegado() && ctx.filialSaoPaulo()) {
            return CanalEmissaoFiscal.ECF_LEGADO;
        }
        return null;
    }

    private void validarLimiteValor(CanalEmissaoFiscal canal, ContextoDecisaoCanal ctx) {
        BigDecimal valor = ctx.valorVenda();
        switch (canal) {
            case NFCE -> {
                if (ctx.cpfCnpjIdentificado()) {
                    if (valor.compareTo(limiteNfceComIdentificacao) > 0) {
                        throw new RegraNegocioException("Devido a legislacao fiscal do estado para emissao da "
                                + "NFC-e^nao e' permitido a venda em Cupom Fiscal acima de R$ " + limiteNfceComIdentificacao + ".");
                    }
                } else if (valor.compareTo(limiteNfceSemIdentificacao) > 0) {
                    throw new RegraNegocioException("Devido a legislacao fiscal do estado para emissao da NFC-e^"
                            + "nao e' permitido a venda em Cupom Fiscal acima de R$ 10.000,00^ao Consumidor nao identificado.");
                }
            }
            case SAT, MFE -> {
                if (valor.compareTo(limiteSatMfe) > 0) {
                    throw new RegraNegocioException("Devido a legislacao fiscal do estado para emissao da "
                            + "CF-e SAT^nao e' permitido a venda em Cupom Fiscal acima de R$ 10.000,00.");
                }
            }
            case ECF_LEGADO -> {
                if (valor.compareTo(limiteEcfLegado) > 0) {
                    throw new RegraNegocioException("Devido a legislacao fiscal do estado de Sao Paulo,^"
                            + "nao e' permitido a venda em Cupom Fiscal acima de R$ 10.000,00.");
                }
            }
            default -> { }
        }
    }
}
