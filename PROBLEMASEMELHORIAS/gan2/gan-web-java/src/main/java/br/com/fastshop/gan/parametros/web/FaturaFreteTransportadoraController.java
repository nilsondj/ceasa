package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.FaturaFreteTransportadora;
import br.com.fastshop.gan.parametros.domain.ItemFreteRateado;
import br.com.fastshop.gan.parametros.domain.ItemRateioFrete;
import br.com.fastshop.gan.parametros.domain.ResultadoReconciliacaoTotaisFatura;
import br.com.fastshop.gan.parametros.repository.FaturaFreteTransportadoraRepository;
import br.com.fastshop.gan.parametros.service.FechamentoFaturaFreteService;
import br.com.fastshop.gan.parametros.service.GeracaoTituloFreteService;
import br.com.fastshop.gan.parametros.service.ReconciliacaoTotaisFaturaService;
import br.com.fastshop.gan.parametros.service.RateioFreteService;
import br.com.fastshop.gan.parametros.web.dto.RatearFreteRequest;
import br.com.fastshop.gan.parametros.web.dto.ReconciliarTotaisFaturaRequest;
import br.com.fastshop.gan.parametros.web.dto.ValidarCabecalhoFaturaRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Fatura de frete a pagar à transportadora — equivalente à opção "MANUAL" de `TRANS1` (`trans1_1`). */
@RestController
@RequestMapping("/api/parametros/frete/transportadora")
public class FaturaFreteTransportadoraController {

    private final FechamentoFaturaFreteService fechamentoFaturaFreteService;
    private final RateioFreteService rateioFreteService;
    private final ReconciliacaoTotaisFaturaService reconciliacaoTotaisFaturaService;
    private final GeracaoTituloFreteService geracaoTituloFreteService;
    private final FaturaFreteTransportadoraRepository repository;

    public FaturaFreteTransportadoraController(FechamentoFaturaFreteService fechamentoFaturaFreteService,
                                                RateioFreteService rateioFreteService,
                                                ReconciliacaoTotaisFaturaService reconciliacaoTotaisFaturaService,
                                                GeracaoTituloFreteService geracaoTituloFreteService,
                                                FaturaFreteTransportadoraRepository repository) {
        this.fechamentoFaturaFreteService = fechamentoFaturaFreteService;
        this.rateioFreteService = rateioFreteService;
        this.reconciliacaoTotaisFaturaService = reconciliacaoTotaisFaturaService;
        this.geracaoTituloFreteService = geracaoTituloFreteService;
        this.repository = repository;
    }

    @PostMapping("/validar-cabecalho")
    public void validarCabecalho(@Valid @RequestBody ValidarCabecalhoFaturaRequest request) {
        fechamentoFaturaFreteService.validarDataVencimento(request.dataVencimento(), request.dataVencimentoJaPreenchida());
        fechamentoFaturaFreteService.validarQuantidadeConhecimentos(request.quantidadeConhecimentos());
        fechamentoFaturaFreteService.validarValorFatura(request.valorFatura());
    }

    @PostMapping("/reconciliar-totais")
    public ResultadoReconciliacaoTotaisFatura reconciliarTotais(@Valid @RequestBody ReconciliarTotaisFaturaRequest request) {
        return reconciliacaoTotaisFaturaService.reconciliar(request.quantidadeGravada(), request.quantidadeRecalculada(),
                request.valorGravado(), request.valorRecalculado());
    }

    @PostMapping("/rateio")
    public List<ItemFreteRateado> ratear(@Valid @RequestBody RatearFreteRequest request) {
        List<ItemRateioFrete> itens = request.itens().stream()
                .map(i -> new ItemRateioFrete(i.chaveNotaFiscal(), i.cubagem()))
                .toList();
        return rateioFreteService.ratear(request.valorTotalFatura(), itens, request.tituloJaGerado());
    }

    @PostMapping("/{id}/efetivar")
    public boolean efetivar(@PathVariable Long id) {
        FaturaFreteTransportadora fatura = repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Fatura de frete nao encontrada: " + id));
        return geracaoTituloFreteService.efetivar(fatura);
    }
}
