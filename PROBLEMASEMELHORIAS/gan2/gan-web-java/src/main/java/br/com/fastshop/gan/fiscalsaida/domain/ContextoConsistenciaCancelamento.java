package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * Entrada de {@code ConsistenciaCancelamentoSaidaService} — o estado já resolvido pelo chamador
 * necessário para replicar as checagens de {@code Consiste_Canc_Saida()}
 * (`ganlib3.prg:16385-16650`). Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, tabela de "Regras de
 * consistência antes de permitir o cancelamento de VENDA".
 *
 * <p>Campos de tabelas satélites (pré-romaneio, devolução parcial, conhecimento de embarque,
 * remessa) são recebidos como booleanos já resolvidos — este serviço decide apenas a combinação
 * das regras, não consulta nenhuma tabela.
 */
public record ContextoConsistenciaCancelamento(
        boolean serieCupomEcfLegado,
        boolean tipoDocumentoEstornado,
        boolean dataAnteriorAoFechamentoMesFiscal,
        boolean mesEmissaoDiferenteDoAtual,
        boolean usuarioAutorizadoCancelarForaDoMes,
        boolean temPreRomaneioVinculado,
        boolean temDevolucaoParcial,
        boolean jaCancelada,
        boolean jaDevolvida,
        boolean tipoRetira,
        boolean jaExpedida,
        boolean temConhecimentoEmbarque,
        boolean tipoVfN1MfComRemessaEmitida,
        boolean tipoTaBlocoKComRetornoTbAbertO,
        boolean canalSat,
        boolean referenciaSatNaoEncontrada,
        boolean satJaAprovado,
        boolean satJaCanceladoOuInutilizado,
        boolean referenciaFrNfeNaoEncontrada,
        boolean emContingencia,
        boolean prazoLegalExcedido,
        boolean usuarioPodeIgnorarPrazo,
        boolean emProcessamento,
        boolean faturamentoComRemessaEmitida,
        boolean existeRemessaVinculadaMaisRecente,
        boolean temGarantiaComplementar
) {
}
