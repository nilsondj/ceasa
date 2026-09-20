package br.com.fastshop.gan.cadastros.web;

import br.com.fastshop.gan.cadastros.service.CepService;
import br.com.fastshop.gan.cadastros.web.dto.CepResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Equivalente a {@code BuscaCEP}/{@code TelaCEP} do legado, exposto como endpoint público. */
@RestController
@RequestMapping("/api/cep")
public class CepController {

    private final CepService cepService;

    public CepController(CepService cepService) {
        this.cepService = cepService;
    }

    @GetMapping("/{cep}")
    public CepResponse buscar(@PathVariable String cep) {
        return CepResponse.de(cepService.buscar(cep));
    }
}
