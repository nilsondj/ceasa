package br.com.fastshop.gan.diversos.correio.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record CadastrarObjetoPostalRequest(@NotNull Long numeroSequencial, @NotBlank String filialObjeto,
                                            @NotBlank String tipo, String codigoObjeto, LocalDate validade) {
}
