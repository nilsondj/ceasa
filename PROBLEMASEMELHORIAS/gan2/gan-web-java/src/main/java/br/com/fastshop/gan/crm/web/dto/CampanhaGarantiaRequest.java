package br.com.fastshop.gan.crm.web.dto;

import br.com.fastshop.gan.crm.domain.StatusCampanhaGarantia;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record CampanhaGarantiaRequest(
        @NotBlank String certificado,
        @NotBlank String codigoCliente,
        String tipoPlano,
        @NotNull LocalDate dataInicio,
        @NotNull LocalDate dataTermino,
        @NotNull StatusCampanhaGarantia status,
        String marca,
        String modelo,
        String notaFiscal
) {
}
