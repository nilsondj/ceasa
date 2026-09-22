package br.com.fastshop.gan.catalogo.web.dto;

import br.com.fastshop.gan.catalogo.domain.CodigoBarras;

public record CodigoBarrasResponse(Long id, String produtoSku, String codigoEan, boolean validado) {
    public static CodigoBarrasResponse de(CodigoBarras codigoBarras) {
        return new CodigoBarrasResponse(codigoBarras.getId(), codigoBarras.getProduto().getId().getSku(),
                codigoBarras.getCodigoEan(), codigoBarras.isValidado());
    }
}
