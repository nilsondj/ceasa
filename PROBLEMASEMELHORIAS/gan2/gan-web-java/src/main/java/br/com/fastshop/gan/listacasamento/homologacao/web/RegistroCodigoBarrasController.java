package br.com.fastshop.gan.listacasamento.homologacao.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import br.com.fastshop.gan.listacasamento.homologacao.repository.RegistroCodigoBarrasRepository;
import br.com.fastshop.gan.listacasamento.homologacao.service.CadastroRegistroCodigoBarrasService;
import br.com.fastshop.gan.listacasamento.homologacao.service.ResolucaoEanService;
import br.com.fastshop.gan.listacasamento.homologacao.web.dto.CadastrarRegistroCodigoBarrasRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cadastro e resolução de código de barras (ECADBAR) — equivalente a {@code cadcodbar()}/{@code Retorna_EAN()}. */
@RestController
@RequestMapping("/api/lista-casamento/codigos-barras")
public class RegistroCodigoBarrasController {

    private final CadastroRegistroCodigoBarrasService cadastroRegistroCodigoBarrasService;
    private final ResolucaoEanService resolucaoEanService;
    private final RegistroCodigoBarrasRepository repository;

    public RegistroCodigoBarrasController(CadastroRegistroCodigoBarrasService cadastroRegistroCodigoBarrasService,
                                           ResolucaoEanService resolucaoEanService,
                                           RegistroCodigoBarrasRepository repository) {
        this.cadastroRegistroCodigoBarrasService = cadastroRegistroCodigoBarrasService;
        this.resolucaoEanService = resolucaoEanService;
        this.repository = repository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroCodigoBarras cadastrar(@Valid @RequestBody CadastrarRegistroCodigoBarrasRequest request) {
        RegistroCodigoBarras novo = new RegistroCodigoBarras();
        novo.setCodigoProduto(request.codigoProduto());
        novo.setCodigoBarraComercial(request.codigoBarraComercial());
        novo.setCodigoBarraOriginalFabricante(request.codigoBarraOriginalFabricante());
        novo.setCodigoBarraFastShop(request.codigoBarraFastShop());
        novo.setTipoBarra(request.tipoBarra());
        novo.setReetiquetado(request.reetiquetado());
        novo.setUsuario(request.usuario());
        return cadastroRegistroCodigoBarrasService.cadastrar(novo, request.mdmAtivo());
    }

    @GetMapping("/{id}/ean")
    public String resolverEan(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean paraPedidoCompra) {
        RegistroCodigoBarras registro = repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Registro de codigo de barras nao encontrado: " + id));
        return resolucaoEanService.resolver(registro, paraPedidoCompra);
    }
}
