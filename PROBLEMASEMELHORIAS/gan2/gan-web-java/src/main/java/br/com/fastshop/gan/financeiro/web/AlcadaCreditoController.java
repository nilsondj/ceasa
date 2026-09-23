package br.com.fastshop.gan.financeiro.web;

import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.GerenciaTabelaFilial;
import br.com.fastshop.gan.financeiro.service.AlcadaCreditoService;
import br.com.fastshop.gan.financeiro.web.dto.AlcadaCreditoResponse;
import br.com.fastshop.gan.financeiro.web.dto.CalcularAlcadaRequest;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cálculo de alçada de liberação de crédito — equivalente a {@code TrazAlcadaCredito}. */
@RestController
@RequestMapping("/api/financeiro/alcada")
public class AlcadaCreditoController {

    private final AlcadaCreditoService alcadaService;

    public AlcadaCreditoController(AlcadaCreditoService alcadaService) {
        this.alcadaService = alcadaService;
    }

    @PostMapping("/calcular")
    public AlcadaCreditoResponse calcular(@RequestBody CalcularAlcadaRequest request) {
        List<GerenciaTabelaFilial> gerencias = request.gerencias() == null ? List.of() : request.gerencias().stream()
                .map(g -> new GerenciaTabelaFilial(g.tabela(), g.filial(), g.ativo()))
                .toList();
        List<String> entradasRegua = request.entradasAlcadaRegua() == null ? List.of() : request.entradasAlcadaRegua();
        AlcadaCredito alcada = alcadaService.calcularAlcada(
                gerencias, entradasRegua, request.master(), request.gerenteLojaNaoRegional());
        return AlcadaCreditoResponse.de(alcada);
    }
}
