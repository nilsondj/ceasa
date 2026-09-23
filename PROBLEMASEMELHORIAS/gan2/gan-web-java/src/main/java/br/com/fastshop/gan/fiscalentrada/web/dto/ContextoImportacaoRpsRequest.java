package br.com.fastshop.gan.fiscalentrada.web.dto;

import br.com.fastshop.gan.fiscalentrada.domain.SituacaoNotaImportada;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ContextoImportacaoRpsRequest(
        boolean inscricaoMunicipalPrestadorEncontrada,
        boolean rpsEncontrado,
        @NotNull SituacaoNotaImportada situacaoNota,
        long numeroNfse,
        LocalDate dataNfse,
        boolean notaJaCanceladaAntes
) {
}
