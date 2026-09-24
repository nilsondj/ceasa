package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record CalcularFretePedidoRequest(@NotNull Integer empresa, @NotBlank String filial, @NotBlank String tabela,
                                          @NotBlank String tipoTransporte, @NotEmpty List<ItemFreteRequest> itens) {
}
