package br.com.fastshop.gan.crm.web.dto;

import br.com.fastshop.gan.crm.domain.CanalVenda;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record AvaliarFiltroRequest(
        @NotEmpty Set<CanalVenda> canaisSelecionados,
        boolean considerarVendaFutura,
        List<FiltroPesquisaAnteriorRequest> pesquisasAnteriores,
        @NotNull CanalVenda canalVendaDoRegistro,
        boolean vendaFutura,
        Map<String, LocalDate> datasRecebimentoPesquisasAnteriores
) {
}
