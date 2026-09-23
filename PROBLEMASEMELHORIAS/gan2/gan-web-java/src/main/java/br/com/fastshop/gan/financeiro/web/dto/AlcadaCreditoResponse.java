package br.com.fastshop.gan.financeiro.web.dto;

import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import java.util.Set;

public record AlcadaCreditoResponse(Set<String> tabelas, Set<String> filiais) {
    public static AlcadaCreditoResponse de(AlcadaCredito alcada) {
        return new AlcadaCreditoResponse(alcada.tabelas(), alcada.filiais());
    }
}
