package br.com.fastshop.gan.parametros.web.dto;

import br.com.fastshop.gan.parametros.domain.CodigoFrete;
import jakarta.validation.constraints.NotNull;

public record ContextoCobrancaFreteRequest(@NotNull CodigoFrete codigoFrete, boolean retirada,
                                            boolean campoRetiradaPreenchido, boolean condicaoPagamentoBndes,
                                            boolean filialComEquipamentoFiscal) {
}
