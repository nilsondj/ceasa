package br.com.fastshop.gan.comissoes.web;

import br.com.fastshop.gan.comissoes.domain.CategoriaComissao;
import br.com.fastshop.gan.comissoes.service.ComissaoMistaService;
import br.com.fastshop.gan.comissoes.web.dto.AcrescimoTetoRequest;
import br.com.fastshop.gan.comissoes.web.dto.CicloResponse;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Comissão Mista — ciclo de apuração, percentual por categoria e acréscimo por teto de faturamento. */
@RestController
@RequestMapping("/api/comissoes/mista")
public class ComissaoMistaController {

    private final ComissaoMistaService comissaoMistaService;

    public ComissaoMistaController(ComissaoMistaService comissaoMistaService) {
        this.comissaoMistaService = comissaoMistaService;
    }

    @GetMapping("/ciclo")
    public CicloResponse ciclo(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return CicloResponse.de(comissaoMistaService.calcularCiclo(data));
    }

    @GetMapping("/percentual")
    public BigDecimal percentual(@RequestParam CategoriaComissao categoria,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return comissaoMistaService.percentualPorCategoria(categoria, data);
    }

    @PostMapping("/acrescimo-teto")
    public BigDecimal acrescimoTeto(@Valid @RequestBody AcrescimoTetoRequest request) {
        return comissaoMistaService.calcularAcrescimoTetoFaturamento(
                request.faturamentoCiclo(), request.teto(), request.data());
    }
}
