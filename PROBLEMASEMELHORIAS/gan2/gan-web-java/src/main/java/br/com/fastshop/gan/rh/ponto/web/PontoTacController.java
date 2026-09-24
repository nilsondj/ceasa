package br.com.fastshop.gan.rh.ponto.web;

import br.com.fastshop.gan.rh.ponto.domain.Afastamento;
import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import br.com.fastshop.gan.rh.ponto.domain.ConfiguracaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LinhaMarcacaoImportada;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.domain.ResultadoAcessoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import br.com.fastshop.gan.rh.ponto.repository.AfastamentoRepository;
import br.com.fastshop.gan.rh.ponto.repository.CargoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.ConfiguracaoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.LiberacaoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import br.com.fastshop.gan.rh.ponto.service.AcessoTacService;
import br.com.fastshop.gan.rh.ponto.service.ExpurgoMarcacaoService;
import br.com.fastshop.gan.rh.ponto.service.ImportacaoMarcacaoService;
import br.com.fastshop.gan.rh.ponto.service.LiberacaoHeService;
import br.com.fastshop.gan.rh.ponto.web.dto.ImportarMarcacaoRequest;
import br.com.fastshop.gan.rh.ponto.web.dto.LiberarHePorGerenteRequest;
import br.com.fastshop.gan.rh.ponto.web.dto.LiberarHeRequest;
import br.com.fastshop.gan.rh.ponto.web.dto.ResultadoAcessoResponse;
import br.com.fastshop.gan.rh.ponto.web.dto.VerificarAcessoRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Controle de ponto eletrônico (TAC) — ver {@code AcessoTacService}. */
@RestController
@RequestMapping("/api/rh/ponto")
public class PontoTacController {

    private final AcessoTacService acessoTacService;
    private final ImportacaoMarcacaoService importacaoMarcacaoService;
    private final LiberacaoHeService liberacaoHeService;
    private final ExpurgoMarcacaoService expurgoMarcacaoService;
    private final MarcacaoRepository marcacaoRepository;
    private final LiberacaoTacRepository liberacaoTacRepository;
    private final CargoTacRepository cargoTacRepository;
    private final ConfiguracaoTacRepository configuracaoTacRepository;
    private final AfastamentoRepository afastamentoRepository;

    public PontoTacController(AcessoTacService acessoTacService, ImportacaoMarcacaoService importacaoMarcacaoService,
                               LiberacaoHeService liberacaoHeService, ExpurgoMarcacaoService expurgoMarcacaoService,
                               MarcacaoRepository marcacaoRepository, LiberacaoTacRepository liberacaoTacRepository,
                               CargoTacRepository cargoTacRepository, ConfiguracaoTacRepository configuracaoTacRepository,
                               AfastamentoRepository afastamentoRepository) {
        this.acessoTacService = acessoTacService;
        this.importacaoMarcacaoService = importacaoMarcacaoService;
        this.liberacaoHeService = liberacaoHeService;
        this.expurgoMarcacaoService = expurgoMarcacaoService;
        this.marcacaoRepository = marcacaoRepository;
        this.liberacaoTacRepository = liberacaoTacRepository;
        this.cargoTacRepository = cargoTacRepository;
        this.configuracaoTacRepository = configuracaoTacRepository;
        this.afastamentoRepository = afastamentoRepository;
    }

    @PostMapping("/acesso")
    public ResultadoAcessoResponse verificarAcesso(@Valid @RequestBody VerificarAcessoRequest request) {
        CargoTac cargo = request.codigoCargo() == null ? null
                : cargoTacRepository.findById(request.codigoCargo()).orElse(null);
        ConfiguracaoTac parametros = (cargo == null || cargo.getCodigoConfiguracaoTac() == null) ? null
                : configuracaoTacRepository.findById(cargo.getCodigoConfiguracaoTac()).orElse(null);
        List<LiberacaoTac> excecoesFilial = liberacaoTacRepository.findByTipoAndFilial(TipoLiberacaoTac.TAC, request.filial());
        List<LiberacaoTac> excecoesFuncionario = liberacaoTacRepository.findByTipoAndCracha(TipoLiberacaoTac.TAC, request.cracha());
        List<Afastamento> afastamentos = afastamentoRepository.findByCracha(request.cracha());
        List<Marcacao> marcacoesDoDia = marcacaoRepository.findByCrachaAndDataAndDescartadaFalseOrderByHora(
                request.cracha(), request.data());
        List<LiberacaoTac> liberacoesHex = liberacaoTacRepository.findByTipoAndCracha(TipoLiberacaoTac.HEX, request.cracha());

        ResultadoAcessoTac resultado = acessoTacService.verificarAcesso(request.filial(), request.data(),
                request.minutoAtualDoDia(), excecoesFilial, excecoesFuncionario, cargo, afastamentos, marcacoesDoDia,
                parametros, liberacoesHex);
        return ResultadoAcessoResponse.de(resultado);
    }

    @PostMapping("/marcacoes/importar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void importarMarcacao(@Valid @RequestBody ImportarMarcacaoRequest request) {
        importacaoMarcacaoService.processar(
                new LinhaMarcacaoImportada(request.operacao(), request.cracha(), request.data(), request.hora(),
                        request.tipo()),
                request.intervaloDescarteSegundos());
    }

    @PostMapping("/liberacoes-he/autoliberar")
    public LiberacaoTac autoliberar(@Valid @RequestBody LiberarHeRequest request, Authentication authentication) {
        return liberacaoHeService.autoliberar(request.cracha(), request.filial(), request.agora(),
                request.minutosAdicionais(), usuario(authentication));
    }

    @PostMapping("/liberacoes-he/gerente")
    public LiberacaoTac liberarPorGerente(@Valid @RequestBody LiberarHePorGerenteRequest request,
                                           Authentication authentication) {
        return liberacaoHeService.liberarPorGerente(request.cracha(), request.filial(), request.agora(),
                request.minutosAdicionais(), usuario(authentication), request.autorizadoPorGerente());
    }

    @PostMapping("/marcacoes/expurgo")
    public long expurgarMarcacoesAntigas() {
        return expurgoMarcacaoService.expurgar(LocalDate.now());
    }

    private String usuario(Authentication authentication) {
        return authentication != null ? authentication.getName() : "desconhecido";
    }
}
