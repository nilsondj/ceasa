package br.com.fastshop.gan.financeiro.web.dto;

import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LiberacaoCreditoResponse(
        Long id,
        String filialLiberacao,
        String usuarioLiberacao,
        LocalDateTime dataLiberacao,
        BigDecimal valor
) {
    public static LiberacaoCreditoResponse de(LiberacaoCredito liberacao) {
        return new LiberacaoCreditoResponse(liberacao.getId(), liberacao.getFilialLiberacao(),
                liberacao.getUsuarioLiberacao(), liberacao.getDataLiberacao(), liberacao.getValor());
    }
}
