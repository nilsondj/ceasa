package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.parametros.domain.ContextoCfopVenda;
import br.com.fastshop.gan.parametros.domain.ContextoRetornaCfop;
import br.com.fastshop.gan.parametros.domain.ResultadoCfop;
import br.com.fastshop.gan.parametros.domain.SufixoCfop;
import br.com.fastshop.gan.parametros.repository.SufixoCfopRepository;
import br.com.fastshop.gan.parametros.service.CfopService;
import br.com.fastshop.gan.parametros.service.DeterminacaoCfopVendaService;
import br.com.fastshop.gan.parametros.web.dto.ContextoCfopVendaRequest;
import br.com.fastshop.gan.parametros.web.dto.ContextoRetornaCfopRequest;
import br.com.fastshop.gan.parametros.web.dto.SufixoCfopRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Determinação de CFOP — equivalente a {@code acfop()}/{@code Retorna_CfOP()}. */
@RestController
@RequestMapping("/api/parametros/fiscal/cfop")
public class CfopController {

    private final DeterminacaoCfopVendaService determinacaoCfopVendaService;
    private final CfopService cfopService;
    private final SufixoCfopRepository sufixoCfopRepository;

    public CfopController(DeterminacaoCfopVendaService determinacaoCfopVendaService, CfopService cfopService,
                           SufixoCfopRepository sufixoCfopRepository) {
        this.determinacaoCfopVendaService = determinacaoCfopVendaService;
        this.cfopService = cfopService;
        this.sufixoCfopRepository = sufixoCfopRepository;
    }

    @PostMapping("/venda")
    public ResultadoCfop determinarVenda(@Valid @RequestBody ContextoCfopVendaRequest request) {
        return determinacaoCfopVendaService.determinar(new ContextoCfopVenda(
                request.ufFilial(), request.ufCliente(), request.cidadeCliente(), request.contribuinte(),
                request.tipoMovimento(), request.comSubstituicaoTributaria(), request.temConvenioIcms(),
                request.filialVenda()));
    }

    @PostMapping("/movimento")
    public ResultadoCfop determinarMovimento(@Valid @RequestBody ContextoRetornaCfopRequest request) {
        return cfopService.determinar(new ContextoRetornaCfop(
                request.tipoMovimento(), request.movimentoDeEntrada(), request.ufOrigem(), request.ufDestino(),
                request.comSubstituicaoTributaria(), request.fba(), request.cfopOrigem()));
    }

    @PostMapping("/sufixos")
    @ResponseStatus(HttpStatus.CREATED)
    public SufixoCfop cadastrarSufixo(@Valid @RequestBody SufixoCfopRequest request) {
        return sufixoCfopRepository.save(new SufixoCfop(
                request.tipoMovimento(), request.comSubstituicaoTributaria(), request.sufixo()));
    }
}
