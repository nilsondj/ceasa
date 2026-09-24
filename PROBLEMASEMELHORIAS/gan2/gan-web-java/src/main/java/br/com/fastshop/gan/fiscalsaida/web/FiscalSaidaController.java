package br.com.fastshop.gan.fiscalsaida.web;

import br.com.fastshop.gan.fiscalsaida.domain.ContextoDecisaoCanal;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoDecisaoCanal;
import br.com.fastshop.gan.fiscalsaida.service.DecisaoCanalEmissaoService;
import br.com.fastshop.gan.fiscalsaida.service.IsContribuinteService;
import br.com.fastshop.gan.fiscalsaida.web.dto.DecidirCanalRequest;
import br.com.fastshop.gan.fiscalsaida.web.dto.VerificarContribuinteRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Decisão de canal de emissão e verificação de contribuinte — equivalentes a {@code Gera_PKNota_Cx}/{@code IsContribuinte}. */
@RestController
@RequestMapping("/api/fiscal-saida")
public class FiscalSaidaController {

    private final DecisaoCanalEmissaoService decisaoCanalEmissaoService;
    private final IsContribuinteService isContribuinteService;

    public FiscalSaidaController(DecisaoCanalEmissaoService decisaoCanalEmissaoService,
                                  IsContribuinteService isContribuinteService) {
        this.decisaoCanalEmissaoService = decisaoCanalEmissaoService;
        this.isContribuinteService = isContribuinteService;
    }

    @PostMapping("/decidir-canal")
    public ResultadoDecisaoCanal decidirCanal(@Valid @RequestBody DecidirCanalRequest request) {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(request.tipoPessoa(), request.filialTemNfce(),
                request.filialTemSat(), request.filialTemMfe(), request.filialTemEcfLegado(),
                request.mfeEmContingencia(), request.filialCdComBalcao(), request.contribuinte(),
                request.pafForcado(), request.filialUltraFastSemPdvFiscal(), request.filialEcommerce(),
                request.condicaoPagamentoVlOuBb(), request.filialCdComEntregaFutura(),
                request.celularPosPagoVinculado(), request.cpfCnpjIdentificado(), request.filialSaoPaulo(),
                request.valorVenda());
        return decisaoCanalEmissaoService.decidir(ctx);
    }

    @PostMapping("/verificar-contribuinte")
    public boolean verificarContribuinte(@Valid @RequestBody VerificarContribuinteRequest request) {
        return isContribuinteService.isContribuinte(request.tipoPessoa(), request.inscricaoEstadual(),
                request.isento(), request.modoPaf(), request.operadorLogistico());
    }
}
