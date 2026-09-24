package br.com.fastshop.gan.diversos.correio.web.dto;

import br.com.fastshop.gan.diversos.correio.domain.ItemReservaPostal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record ReservarRomaneioRequest(@NotNull Integer empresa, @NotBlank String filial, @NotNull Long romaneio,
                                       @NotNull LocalDate data, @NotEmpty List<ItemReservaPostal> itens) {
}
