package br.com.fastshop.gan.fiscalsaida.web.dto;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record DecidirCanalRequest(
        @NotNull TipoPessoa tipoPessoa,
        boolean filialTemNfce,
        boolean filialTemSat,
        boolean filialTemMfe,
        boolean filialTemEcfLegado,
        boolean mfeEmContingencia,
        boolean filialCdComBalcao,
        boolean contribuinte,
        boolean pafForcado,
        boolean filialUltraFastSemPdvFiscal,
        boolean filialEcommerce,
        boolean condicaoPagamentoVlOuBb,
        boolean filialCdComEntregaFutura,
        boolean celularPosPagoVinculado,
        boolean cpfCnpjIdentificado,
        boolean filialSaoPaulo,
        @NotNull BigDecimal valorVenda
) {
}
