package br.com.fastshop.gan.parametros.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ValidarCabecalhoFaturaRequest(LocalDate dataVencimento, boolean dataVencimentoJaPreenchida,
                                             Integer quantidadeConhecimentos, BigDecimal valorFatura) {
}
