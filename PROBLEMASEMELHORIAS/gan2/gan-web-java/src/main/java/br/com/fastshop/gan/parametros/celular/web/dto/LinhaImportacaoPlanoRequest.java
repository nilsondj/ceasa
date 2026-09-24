package br.com.fastshop.gan.parametros.celular.web.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record LinhaImportacaoPlanoRequest(@NotBlank String operadora, @NotBlank String codigoPlano,
                                           String planoAtivo, String tipoPlano, String tecel, String modalidade,
                                           BigDecimal valorPlano) {
}
