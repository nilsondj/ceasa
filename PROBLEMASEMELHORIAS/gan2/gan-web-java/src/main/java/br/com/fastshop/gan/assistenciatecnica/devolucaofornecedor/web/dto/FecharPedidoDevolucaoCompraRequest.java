package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FecharPedidoDevolucaoCompraRequest(@NotNull Long numeroNotaFiscal, @NotBlank String serieNotaFiscal,
                                                   @NotBlank String tipoDocumento, @NotNull Integer codigoEvento,
                                                   @NotBlank String usuario) {
}
