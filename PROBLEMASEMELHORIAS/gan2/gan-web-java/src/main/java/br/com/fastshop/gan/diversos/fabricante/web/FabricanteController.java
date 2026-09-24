package br.com.fastshop.gan.diversos.fabricante.web;

import br.com.fastshop.gan.diversos.fabricante.service.ResolucaoFabricanteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/diversos/fabricantes")
public class FabricanteController {

    private final ResolucaoFabricanteService resolucaoFabricanteService;

    public FabricanteController(ResolucaoFabricanteService resolucaoFabricanteService) {
        this.resolucaoFabricanteService = resolucaoFabricanteService;
    }

    @GetMapping("/por-codigo-produto/{codigoProduto}")
    public String resolverPorCodigoProduto(@PathVariable String codigoProduto) {
        return resolucaoFabricanteService.resolverNomePorCodigoProduto(codigoProduto);
    }
}
