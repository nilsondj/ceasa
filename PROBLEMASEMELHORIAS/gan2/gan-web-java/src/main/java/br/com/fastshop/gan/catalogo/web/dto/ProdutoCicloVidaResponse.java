package br.com.fastshop.gan.catalogo.web.dto;

import br.com.fastshop.gan.estoque.domain.Produto;
import java.time.LocalDate;

public record ProdutoCicloVidaResponse(
        String sku,
        boolean ativo,
        boolean foraDeLinha,
        LocalDate dataForaDeLinha,
        boolean substituido,
        String skuProdutoSubstituto,
        boolean bloqueioPedidoAntecipado
) {
    public static ProdutoCicloVidaResponse de(Produto produto) {
        return new ProdutoCicloVidaResponse(produto.getId().getSku(), produto.isAtivo(), produto.isForaDeLinha(),
                produto.getDataForaDeLinha(), produto.isSubstituido(), produto.getSkuProdutoSubstituto(),
                produto.isBloqueioPedidoAntecipado());
    }
}
