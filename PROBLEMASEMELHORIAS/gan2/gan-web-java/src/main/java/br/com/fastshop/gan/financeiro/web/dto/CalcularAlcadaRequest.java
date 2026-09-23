package br.com.fastshop.gan.financeiro.web.dto;

import java.util.List;

public record CalcularAlcadaRequest(
        List<GerenciaTabelaFilialRequest> gerencias,
        List<String> entradasAlcadaRegua,
        boolean master,
        boolean gerenteLojaNaoRegional
) {
}
