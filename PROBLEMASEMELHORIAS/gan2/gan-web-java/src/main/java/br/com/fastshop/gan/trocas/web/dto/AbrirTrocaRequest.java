package br.com.fastshop.gan.trocas.web.dto;

import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record AbrirTrocaRequest(
        @NotNull Integer empresaCodigo,
        @NotBlank String empresaFilial,
        @NotBlank String nfNumero,
        @NotBlank String nfSerie,
        @NotBlank String nfFilial,
        LocalDate nfDataEmissao,
        LocalDate nfDataExpedicao,
        LocalDate nfDataEntrega,
        String codigoCliente,
        @NotNull SubtipoTroca subtipo,
        boolean notaFiscalFba
) {
}
