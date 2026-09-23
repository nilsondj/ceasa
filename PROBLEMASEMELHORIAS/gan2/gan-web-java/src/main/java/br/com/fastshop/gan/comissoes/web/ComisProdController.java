package br.com.fastshop.gan.comissoes.web;

import br.com.fastshop.gan.comissoes.domain.ContextoComissaoServico;
import br.com.fastshop.gan.comissoes.service.ComisProdService;
import br.com.fastshop.gan.comissoes.web.dto.ComisProdRequest;
import br.com.fastshop.gan.comissoes.web.dto.ComisProdResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cascata de comissão de serviço — equivalente a {@code ComisProd()}. Ver {@code ComisProdService}. */
@RestController
@RequestMapping("/api/comissoes/servicos")
public class ComisProdController {

    private final ComisProdService comisProdService;

    public ComisProdController(ComisProdService comisProdService) {
        this.comisProdService = comisProdService;
    }

    @PostMapping("/calcular")
    public ComisProdResponse calcular(@Valid @RequestBody ComisProdRequest request) {
        ContextoComissaoServico ctx = new ContextoComissaoServico(
                request.codigoProduto(),
                request.valor(),
                request.dataVenda(),
                request.tabela(),
                request.conjunto(),
                request.baseCalculoConjunto(),
                request.vendedorM1(),
                request.percentualM1(),
                request.vendedorComissaoMista(),
                request.percentualComissaoMista());
        return ComisProdResponse.de(comisProdService.calcular(ctx));
    }
}
