package br.com.fastshop.gan.listacasamento.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ValidarCadastroListaRequest(@NotBlank String cpfNoivo, @NotBlank String cpfNoiva,
                                           boolean cpfNoivoJaTemListaAberta, boolean cpfNoivaJaTemListaAberta,
                                           @NotNull LocalDate dataCasamento, int diasLimite) {
}
