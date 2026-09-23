package br.com.fastshop.gan.parametros.domain;

/**
 * Entrada da determinação de CFOP de venda — equivalente aos parâmetros de {@code acfop()}
 * (`ganlib5.prg:5397-5471`). Ver {@code DeterminacaoCfopVendaService}.
 *
 * @param ufFilial       UF da filial de venda
 * @param ufCliente      UF do cliente (ou a própria UF da filial, quando a venda força "dentro do
 *                       estado" — resolvido por quem chama, equivalente a
 *                       {@code lForcaDentroDoEstado})
 * @param cidadeCliente  código da cidade do cliente, usado para checar Zona Franca de Manaus
 * @param contribuinte   {@code true} se o cliente é contribuinte de ICMS
 * @param tipoMovimento  código interno de 2 letras (ex. {@code "VM"})
 * @param comSubstituicaoTributaria produto com substituição tributária
 * @param temConvenioIcms {@code true} se existe convênio ICMS entre as UFs para o produto —
 *                       resolvido externamente, equivalente a {@code TemConvenio(...)}
 * @param filialVenda    código da filial de venda, usado na exceção {@code _BGS2022}
 */
public record ContextoCfopVenda(
        String ufFilial,
        String ufCliente,
        String cidadeCliente,
        boolean contribuinte,
        String tipoMovimento,
        boolean comSubstituicaoTributaria,
        boolean temConvenioIcms,
        String filialVenda
) {
}
