package br.com.fastshop.gan.trocas.web.dto;

/**
 * Reúne, num único payload de tela, tanto os campos gravados na ficha (motivo, ocorrência,
 * avaliação física do produto) quanto os sinais de contexto que {@code RegraElegibilidadeService}
 * precisa mas não pertencem à ficha em si (ver {@code ContextoAvaliacao}).
 */
public record AvaliacaoRequest(
        Integer motivoCodigo,
        String ocorrenciaCodigo,
        Boolean lacrado,
        Boolean embalagemCompleta,
        Boolean completo,
        Boolean avariado,
        Boolean usado,
        Boolean defeitoFuncional,
        boolean isListaCasamento,
        boolean retiradoPorConvidados,
        boolean produtoNoEstadoSemDefeitoConfirmado,
        boolean trocaParcial,
        boolean nfMesmoDia,
        boolean linhaBranca,
        boolean notaTipoRu
) {
}
