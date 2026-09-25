package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.ContextoConsistenciaCancelamento;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoConsistenciaCancelamento;
import org.springframework.stereotype.Service;

/**
 * Valida se uma NF de venda pode ser cancelada — equivalente a {@code Consiste_Canc_Saida(pKeyDoc,
 * lSemMsg)} (`ganlib3.prg:16385-16650`), que **valida sem alterar nada**. Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, tabela de condições
 * bloqueantes.
 *
 * <p>Curto-circuita na primeira condição bloqueante encontrada, na mesma ordem do legado — não
 * agrega todos os erros de uma vez, replicando o comportamento de {@code MyAlert} + abort.
 *
 * <p><b>Fora desta versão</b>: a busca da nota em si (equivalente a "Nao achei esta nota Fiscal no
 * Reg.de Saidas...") é responsabilidade do chamador, que só invoca este serviço com o item já
 * resolvido.
 */
@Service
public class ConsistenciaCancelamentoSaidaService {

    public ResultadoConsistenciaCancelamento validar(ContextoConsistenciaCancelamento ctx, int prazoCancelamentoHoras) {
        if (ctx.serieCupomEcfLegado()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("Nao pode cancelar cupom ECF...");
        }
        if (ctx.tipoDocumentoEstornado()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("Nota fiscal estornada, nao pode ser cancelada..");
        }
        if (ctx.dataAnteriorAoFechamentoMesFiscal()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("Mes fechado para este documento Fiscal...");
        }
        if (ctx.mesEmissaoDiferenteDoAtual() && !ctx.usuarioAutorizadoCancelarForaDoMes()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Nota Fiscal nao pode ser cancelada (1).^Favor entrar em contato com a Area Fiscal.");
        }
        if (ctx.temPreRomaneioVinculado()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("N.Fiscal com Pre'Romaneio: <nro>");
        }
        if (ctx.temDevolucaoParcial()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("Nota fiscal com devolucao parcial...");
        }
        if (ctx.jaCancelada()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("NF.ja'cancelada...");
        }
        if (ctx.jaDevolvida()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("NF. devolvida");
        }
        if (!ctx.tipoRetira() && ctx.jaExpedida()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado("NF. ja'expedida");
        }
        if (ctx.temConhecimentoEmbarque()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Ja' tem Conhecimento de Embarque nao posso aceitar...");
        }
        if (ctx.tipoVfN1MfComRemessaEmitida()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Esta NF possui remessas emitidas^Cancele ou devolva as remessas primeiro.");
        }
        if (ctx.tipoTaBlocoKComRetornoTbAbertO()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Esta NF tipo=TA possui retornos TB vinculados^Cancele ou devolva as TBs primeiro.");
        }
        if (ctx.canalSat()) {
            if (ctx.referenciaSatNaoEncontrada()) {
                return ResultadoConsistenciaCancelamento.criarBloqueado(
                        "Referencia a CF-e SAT nao encontrada.^Nao sera permitido o cancelamento!");
            }
            if (ctx.satJaAprovado()) {
                return ResultadoConsistenciaCancelamento.criarBloqueado(
                        "CF-e SAT ja aprovada.^Permitido efetuar o cancelamento apenas pelo modulo TROCAS!");
            }
            if (ctx.satJaCanceladoOuInutilizado()) {
                return ResultadoConsistenciaCancelamento.criarBloqueado(
                        "CF-e SAT ja inutilizada.^nao sera possivel efetuar o cancelamento!");
            }
        }
        if (ctx.referenciaFrNfeNaoEncontrada()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Referencia a NFe/NFCe nao encontrada.^Nao sera permitido o cancelamento!");
        }
        if (ctx.emContingencia()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "NFe/NFCe emitida a modo de contingencia.^Nao sera permitido o cancelamento!");
        }
        if (ctx.prazoLegalExcedido() && !ctx.usuarioPodeIgnorarPrazo()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "A emissao da NFe/NFCe foi efetuada a mais de " + prazoCancelamentoHoras
                            + "hrs.^Nao sera permitido o cancelamento!");
        }
        if (ctx.emProcessamento()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "NFe/NFCe esta em processamento pela SEFAZ.^Cancelamento nao permitido.");
        }
        if (ctx.faturamentoComRemessaEmitida()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Faturamento Vinculado ja' com NF.Remessa emitida...");
        }
        if (ctx.existeRemessaVinculadaMaisRecente()) {
            return ResultadoConsistenciaCancelamento.criarBloqueado(
                    "Existe NF.Remessa: <nro> Voce tem cancelar primeiro...");
        }
        if (ctx.temGarantiaComplementar()) {
            return ResultadoConsistenciaCancelamento.criarLiberado(
                    "NF.c/Gar.Complementar, proceder ajustes posteriores...");
        }
        return ResultadoConsistenciaCancelamento.criarLiberado(null);
    }
}
