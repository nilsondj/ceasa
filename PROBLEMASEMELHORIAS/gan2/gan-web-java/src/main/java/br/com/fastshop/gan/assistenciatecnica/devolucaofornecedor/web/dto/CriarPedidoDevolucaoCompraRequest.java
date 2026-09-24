package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record CriarPedidoDevolucaoCompraRequest(@NotNull Integer empresa, @NotBlank String filial,
                                                  @NotBlank String fornecedor, String chaveDocumentoEstoque,
                                                  BigDecimal valorIcms, BigDecimal valorIcmsSt, BigDecimal valorIpi,
                                                  BigDecimal valorPis, BigDecimal valorCofins, BigDecimal valorFrete,
                                                  BigDecimal valorEncargoCompra,
                                                  @NotEmpty List<ItemDevolucaoCompraRequest> itens) {
}
