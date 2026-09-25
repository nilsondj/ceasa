package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoConsistenciaCancelamentoEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoConsistenciaCancelamentoEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Valida se uma nota de entrada pode ser cancelada — equivalente aos bloqueios de pré-condição de
 * {@code canc_dev.prg} (seção 5.1) seguidos de {@code Consiste_Canc_Entrada}
 * (`ganlib3.prg:16695-16834+`, seção 5.3). A checagem de prazo legal SEFAZ é **idêntica** à do
 * lado de saída (`ganlib3.prg:16737-16769`, mesma regra 168h/24h de
 * {@code PrazoCancelamentoService}, reaproveitada aqui em vez de duplicada) — só se aplica quando
 * {@code TEMISINT} e o tipo de documento não é MD/R2. Curto-circuita na primeira condição
 * bloqueante, na mesma ordem do legado. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seções 5.1/5.3.
 *
 * <p><b>Fora desta versão</b>: o vínculo com troca ativa (`ganlib3.prg:16795-16834+`) tem "lógica
 * não totalmente lida — duas implementações paralelas Oracle/legado" segundo a própria Fase 2; a
 * mensagem de bloqueio abaixo para esse caso não é uma citação literal do legado (a Fase 2 não
 * confirmou o texto exato), só a condição de bloqueio em si.
 */
@Service
public class ConsistenciaCancelamentoEntradaService {

    private static final Set<TipoDocumentoEntrada> TIPOS_ELEGIVEIS_CHECAGEM_CAIXA = Set.of(
            TipoDocumentoEntrada.DV, TipoDocumentoEntrada.DF, TipoDocumentoEntrada.CY,
            TipoDocumentoEntrada.N2, TipoDocumentoEntrada.MD, TipoDocumentoEntrada.R2);

    private static final Set<TipoDocumentoEntrada> TIPOS_ELEGIVEIS_CHECAGEM_TROCA = Set.of(
            TipoDocumentoEntrada.DV, TipoDocumentoEntrada.DF, TipoDocumentoEntrada.N2,
            TipoDocumentoEntrada.MD, TipoDocumentoEntrada.R2);

    private static final Set<TipoDocumentoEntrada> TIPOS_ISENTOS_PRAZO_SEFAZ = Set.of(
            TipoDocumentoEntrada.MD, TipoDocumentoEntrada.R2);

    public ResultadoConsistenciaCancelamentoEntrada validar(ContextoConsistenciaCancelamentoEntrada ctx,
                                                              int prazoCancelamentoHoras) {
        if (ctx.filialFba()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "Nao e permitido cancelar notas do faturamento FBA.^Todo cancelamento deve ser "
                            + "feito pelo portal Amazon.");
        }
        if (ctx.notaEspecificaFba()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "Cancelamento bloqueado!^Esta e uma nota fiscal FBA (Fulfillment by Amazon).^Notas "
                            + "FBA nao podem ser canceladas.^Todo cancelamento deve ser feito pelo portal Amazon.");
        }
        if (ctx.filialWms() && !ctx.confirmacaoWmsFornecida()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "Este cancelamento afeta o WMS, gerar cancelamento fiscal ?");
        }
        if (ctx.jaCancelado()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado("Documento ja' cancelado...");
        }
        if (ctx.mesFiscalFechado()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado("Mes fechado p/este documento...");
        }
        if (ctx.mesEmissaoDiferenteDoAtual()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "Nota Fiscal nao pode ser cancelada (1).^Favor entrar em contato com a Area Fiscal.");
        }
        if (ctx.emitidaInternamente() && !TIPOS_ISENTOS_PRAZO_SEFAZ.contains(ctx.tipoDocumento())) {
            if (!ctx.referenciaFrNfeEncontrada()) {
                return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                        "Referencia a NFe nao encontrada.^Nao sera permitido o cancelamento!");
            }
            if (ctx.emContingencia()) {
                return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                        "NFe emitida a modo de contingencia.^Nao sera permitido o cancelamento!");
            }
            if (ctx.emProcessamentoSefaz()) {
                return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                        "NF esta em processamento pela SEFAZ.^Cancelamento nao permitido.");
            }
            if (ctx.prazoLegalExcedido() && !ctx.usuarioPodeIgnorarPrazo()) {
                return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                        "A emissao da NFe foi efetuada a mais de " + prazoCancelamentoHoras
                                + "hrs.^Nao sera permitido o cancelamento!");
            }
        }
        if (TIPOS_ELEGIVEIS_CHECAGEM_CAIXA.contains(ctx.tipoDocumento()) && ctx.lancadaNoCaixa()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "Esta NF-Dev. esta' lancada no CX. Nao posso cancelar...");
        }
        if (TIPOS_ELEGIVEIS_CHECAGEM_TROCA.contains(ctx.tipoDocumento()) && ctx.trocaVinculadaAindaAtiva()) {
            return ResultadoConsistenciaCancelamentoEntrada.criarBloqueado(
                    "NF com troca vinculada ainda ativa.^Cancele ou desvincule a troca primeiro.");
        }
        return ResultadoConsistenciaCancelamentoEntrada.criarLiberado();
    }
}
