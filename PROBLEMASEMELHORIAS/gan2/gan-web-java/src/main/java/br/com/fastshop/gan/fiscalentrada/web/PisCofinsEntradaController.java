package br.com.fastshop.gan.fiscalentrada.web;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoPisCofinsEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.RegraPiscoent;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoPisCofins;
import br.com.fastshop.gan.fiscalentrada.repository.RegraPiscoentRepository;
import br.com.fastshop.gan.fiscalentrada.service.PisCofinsEntradaService;
import br.com.fastshop.gan.fiscalentrada.web.dto.ContextoPisCofinsEntradaRequest;
import br.com.fastshop.gan.fiscalentrada.web.dto.RegraPiscoentRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** PIS/COFINS na entrada — equivalente a {@code RetCST_PIS_COFINS_Entradas()}. */
@RestController
@RequestMapping("/api/fiscal-entrada/pis-cofins")
public class PisCofinsEntradaController {

    private final PisCofinsEntradaService service;
    private final RegraPiscoentRepository repository;

    public PisCofinsEntradaController(PisCofinsEntradaService service, RegraPiscoentRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping("/determinar")
    public ResultadoPisCofins determinar(@Valid @RequestBody ContextoPisCofinsEntradaRequest request) {
        return service.determinar(new ContextoPisCofinsEntrada(
                request.cfop(), request.linhaProduto(), request.codigoProduto(), request.tipoMovimento(),
                request.suframa(), request.materiaPrimaOuBemComReducaoBaseNegativa(),
                request.notaOrigemBonificacao(), request.devolucaoEmFilialBlocoK()));
    }

    @PostMapping("/regras")
    @ResponseStatus(HttpStatus.CREATED)
    public RegraPiscoent cadastrarRegra(@Valid @RequestBody RegraPiscoentRequest request) {
        RegraPiscoent regra = new RegraPiscoent();
        regra.setCfop(request.cfop());
        regra.setLinha(request.linha());
        regra.setProduto(request.produto());
        regra.setTipoMovimento(request.tipoMovimento());
        regra.setSuframa(request.suframa());
        regra.setCstPis(request.cstPis());
        regra.setAliquotaPis(request.aliquotaPis());
        regra.setCstCofins(request.cstCofins());
        regra.setAliquotaCofins(request.aliquotaCofins());
        return repository.save(regra);
    }
}
