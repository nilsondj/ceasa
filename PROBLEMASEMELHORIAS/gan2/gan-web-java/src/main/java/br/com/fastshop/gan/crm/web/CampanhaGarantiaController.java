package br.com.fastshop.gan.crm.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.crm.domain.CampanhaGarantia;
import br.com.fastshop.gan.crm.repository.CampanhaGarantiaRepository;
import br.com.fastshop.gan.crm.service.CampanhaGarantiaService;
import br.com.fastshop.gan.crm.web.dto.CampanhaGarantiaRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Campanha de marketing vinculada a certificado de garantia — equivalente a {@code GravaGY()}/{@code sCheckVigencia()}. */
@RestController
@RequestMapping("/api/crm/campanhas-garantia")
public class CampanhaGarantiaController {

    private final CampanhaGarantiaRepository repository;
    private final CampanhaGarantiaService service;

    public CampanhaGarantiaController(CampanhaGarantiaRepository repository, CampanhaGarantiaService service) {
        this.repository = repository;
        this.service = service;
    }

    @PostMapping
    public CampanhaGarantia registrar(@Valid @RequestBody CampanhaGarantiaRequest request) {
        if (!service.deveGerarRegistro(request.status(), request.notaFiscal())) {
            throw new RegraNegocioException(
                    "Campanha nao elegivel para registro (status deve ser VENDA_EFETIVADA com nota VM/RM ou sem NF)");
        }
        CampanhaGarantia campanha = new CampanhaGarantia();
        campanha.setCertificado(request.certificado());
        campanha.setCodigoCliente(request.codigoCliente());
        campanha.setTipoPlano(request.tipoPlano());
        campanha.setDataInicio(request.dataInicio());
        campanha.setDataTermino(request.dataTermino());
        campanha.setStatus(request.status());
        campanha.setMarca(request.marca());
        campanha.setModelo(request.modelo());
        campanha.setNotaFiscal(request.notaFiscal());
        return service.registrar(campanha);
    }

    @GetMapping("/certificado/{certificado}")
    public List<CampanhaGarantia> buscarPorCertificado(@PathVariable String certificado) {
        return repository.findByCertificado(certificado);
    }

    @PostMapping("/expirar-vigencia")
    public List<CampanhaGarantia> expirarVigencia(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hoje) {
        return service.expirarPorVigencia(hoje);
    }
}
