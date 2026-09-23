package br.com.fastshop.gan.fiscalentrada.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import br.com.fastshop.gan.fiscalentrada.repository.ControleIcmsStRepository;
import br.com.fastshop.gan.fiscalentrada.service.ControleIcmsStService;
import br.com.fastshop.gan.fiscalentrada.web.dto.ChaveControleStRequest;
import br.com.fastshop.gan.fiscalentrada.web.dto.ConfirmarRecolhimentoRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controle de recolhimento de ICMS-ST — equivalente ao fluxo de confirmação de {@code relst.prg}. */
@RestController
@RequestMapping("/api/fiscal-entrada/icms-st")
public class ControleIcmsStController {

    private final ControleIcmsStService service;
    private final ControleIcmsStRepository repository;

    public ControleIcmsStController(ControleIcmsStService service, ControleIcmsStRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping("/confirmar-recolhimento")
    public ControleIcmsSt confirmarRecolhimento(@Valid @RequestBody ConfirmarRecolhimentoRequest request,
                                                 Authentication authentication) {
        return service.confirmarRecolhimento(request.cnpjFornecedor(), request.numeroNotaFiscal(),
                request.dataEmissaoNota(), request.codigoProduto(), request.valorSt(), request.dataPagamento(),
                usuario(authentication));
    }

    @PostMapping("/importar-pago")
    public ControleIcmsSt importarComoPago(@Valid @RequestBody ChaveControleStRequest request,
                                            Authentication authentication) {
        return service.importarComoPago(request.cnpjFornecedor(), request.numeroNotaFiscal(),
                request.dataEmissaoNota(), request.codigoProduto(), usuario(authentication));
    }

    @PostMapping("/{id}/gerar-gare")
    public ControleIcmsSt gerarGare(@PathVariable Long id) {
        ControleIcmsSt controle = buscarOuFalhar(id);
        service.gerarGare(controle);
        return repository.save(controle);
    }

    @PostMapping("/{id}/contabilizar")
    public ControleIcmsSt contabilizar(@PathVariable Long id) {
        ControleIcmsSt controle = buscarOuFalhar(id);
        service.contabilizar(controle);
        return repository.save(controle);
    }

    @GetMapping("/{id}")
    public ControleIcmsSt buscar(@PathVariable Long id) {
        return buscarOuFalhar(id);
    }

    private String usuario(Authentication authentication) {
        return authentication != null ? authentication.getName() : "desconhecido";
    }

    private ControleIcmsSt buscarOuFalhar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Controle de ICMS-ST nao encontrado: " + id));
    }
}
