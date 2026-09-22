package br.com.fastshop.gan.estoque.web.dto;

import br.com.fastshop.gan.estoque.domain.Produto;

public record ProdutoResponse(String sku, String fabricante, String codigo, String descricao, boolean ativo) {
    public static ProdutoResponse de(Produto produto) {
        return new ProdutoResponse(produto.getId().getSku(), produto.getId().getFabricante(),
                produto.getId().getCodigo(), produto.getDescricao(), produto.isAtivo());
    }
}
