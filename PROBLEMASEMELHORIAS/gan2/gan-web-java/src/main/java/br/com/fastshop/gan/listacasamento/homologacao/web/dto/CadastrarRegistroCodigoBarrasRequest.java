package br.com.fastshop.gan.listacasamento.homologacao.web.dto;

import jakarta.validation.constraints.NotBlank;

public record CadastrarRegistroCodigoBarrasRequest(@NotBlank String codigoProduto, String codigoBarraComercial,
                                                     String codigoBarraOriginalFabricante,
                                                     String codigoBarraFastShop, Integer tipoBarra,
                                                     boolean reetiquetado, String usuario, boolean mdmAtivo) {
}
