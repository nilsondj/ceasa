package br.com.fastshop.gan.catalogo.domain;

import java.math.BigDecimal;

/**
 * Espelha o layout de mensagem `[I]` recebido do MDM em {@code MDM_valida_CadProd()}
 * (`libintegra.prg:11340-11419`) — os campos aqui são os que {@code CadastroProdutoValidator}
 * efetivamente valida nesta primeira versão (um subconjunto representativo das ~30 regras do
 * legado, não a lista completa; ver Javadoc do validador para o que fica de fora).
 *
 * @param codigoLinha        código da linha do produto (2 caracteres)
 * @param codigoTipo         código do tipo/subcategoria (até 4 caracteres)
 * @param skuFabricante      MFAB (2 caracteres)
 * @param skuCodigo          MCOD (até 12 caracteres, MFAB+MCOD ≤ 14)
 * @param codigoEan          EAN do produto (deve ter exatamente 13 caracteres)
 * @param nomeProduto        nome do produto (até 30 caracteres)
 * @param codigoMarca        código do fabricante/marca (2 caracteres)
 * @param origem             origem da mercadoria, valores "0".."8"
 * @param nacionalidade      "N" (nacional) ou "I" (importado)
 * @param substituido        "S"/"N" — se "S", {@code codigoProdutoSubstituto} é obrigatório
 * @param codigoProdutoSubstituto SKU do produto substituto (obrigatório quando substituido="S")
 * @param aliquotaIcms       alíquota de ICMS (deve ser &lt; 100)
 * @param aliquotaIpi        alíquota de IPI (deve ser &lt; 100)
 * @param aliquotaPisCofins  alíquota combinada de PIS/COFINS (deve ser &lt; 100)
 * @param importadoSobEncomenda "S"/"N" (default "N" se nulo)
 * @param usaCaixaMaster     "S"/"N"
 * @param quantidadeCaixasMaster quantidade de caixas master informadas (máximo 8, regra 0108)
 * @param ativo              flag ativo/inativo (obrigatório, regra 0110)
 */
public record SolicitacaoCadastroProduto(
        String codigoLinha,
        String codigoTipo,
        String skuFabricante,
        String skuCodigo,
        String codigoEan,
        String nomeProduto,
        String codigoMarca,
        String origem,
        String nacionalidade,
        String substituido,
        String codigoProdutoSubstituto,
        BigDecimal aliquotaIcms,
        BigDecimal aliquotaIpi,
        BigDecimal aliquotaPisCofins,
        String importadoSobEncomenda,
        String usaCaixaMaster,
        Integer quantidadeCaixasMaster,
        Boolean ativo
) {
}
