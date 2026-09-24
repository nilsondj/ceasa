package br.com.fastshop.gan.crm.web;

import br.com.fastshop.gan.crm.domain.ConfiguracaoExtracao;
import br.com.fastshop.gan.crm.domain.FiltroPesquisaAnterior;
import br.com.fastshop.gan.crm.domain.RegistroCandidato;
import br.com.fastshop.gan.crm.domain.ResultadoFiltro;
import br.com.fastshop.gan.crm.service.FiltroExtracaoService;
import br.com.fastshop.gan.crm.web.dto.AvaliarFiltroRequest;
import jakarta.validation.Valid;
import java.util.Collections;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Filtro de extração de pesquisas de marketing/CRM — equivalente ao núcleo de decisão de {@code extdados.prg}. */
@RestController
@RequestMapping("/api/crm/extracao")
public class FiltroExtracaoController {

    private final FiltroExtracaoService service;

    public FiltroExtracaoController(FiltroExtracaoService service) {
        this.service = service;
    }

    @PostMapping("/avaliar")
    public ResultadoFiltro avaliar(@Valid @RequestBody AvaliarFiltroRequest request) {
        List<FiltroPesquisaAnterior> pesquisas = request.pesquisasAnteriores() == null ? List.of()
                : request.pesquisasAnteriores().stream()
                        .map(p -> new FiltroPesquisaAnterior(p.idPesquisa(), p.acao(), p.periodoInicio(), p.periodoFim()))
                        .toList();
        ConfiguracaoExtracao configuracao = new ConfiguracaoExtracao(
                request.canaisSelecionados(), request.considerarVendaFutura(), pesquisas);
        RegistroCandidato registro = new RegistroCandidato(
                request.canalVendaDoRegistro(), request.vendaFutura(),
                request.datasRecebimentoPesquisasAnteriores() == null
                        ? Collections.emptyMap() : request.datasRecebimentoPesquisasAnteriores());
        return service.avaliar(registro, configuracao);
    }
}
