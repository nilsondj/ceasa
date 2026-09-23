package br.com.fastshop.gan.parametros.domain;

/**
 * Entrada da determinação de CFOP por tipo de movimento — equivalente aos parâmetros de
 * {@code Retorna_CfOP()}. Ver {@code CfopService}.
 *
 * @param tipoMovimento          código interno de 2 letras (ex. {@code "VM"}, {@code "R2"})
 * @param movimentoDeEntrada     {@code true} se {@code ECADMOV->TFUNC} classifica este tipo como
 *                               entrada — resolvido externamente, {@code ECADMOV} não modelada
 *                               aqui (ver nota de escopo em {@code CfopService})
 * @param ufOrigem               UF de origem da operação
 * @param ufDestino              UF de destino da operação
 * @param comSubstituicaoTributaria produto com substituição tributária
 * @param fba                    {@code true} se {@code ehTipoMovFBA(tipoMovimento)} — resolvido
 *                               externamente
 * @param cfopOrigem             CFOP de origem, usado apenas quando {@code fba=true} (reaproveita
 *                               os 3 últimos dígitos)
 */
public record ContextoRetornaCfop(
        String tipoMovimento,
        boolean movimentoDeEntrada,
        String ufOrigem,
        String ufDestino,
        boolean comSubstituicaoTributaria,
        boolean fba,
        String cfopOrigem
) {
}
