package br.com.fastshop.gan.assistenciatecnica.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import br.com.fastshop.gan.assistenciatecnica.repository.LogFichaRepository;
import br.com.fastshop.gan.assistenciatecnica.service.ArquivamentoFichaService;
import br.com.fastshop.gan.assistenciatecnica.service.CriacaoFichaService;
import br.com.fastshop.gan.assistenciatecnica.service.OrcamentoAtService;
import br.com.fastshop.gan.assistenciatecnica.service.TriagemService;
import br.com.fastshop.gan.assistenciatecnica.web.dto.ArquivarFichaRequest;
import br.com.fastshop.gan.assistenciatecnica.web.dto.CriarFichaRequest;
import br.com.fastshop.gan.assistenciatecnica.web.dto.FichaTecnicaResponse;
import br.com.fastshop.gan.assistenciatecnica.web.dto.LogFichaResponse;
import br.com.fastshop.gan.assistenciatecnica.web.dto.ObservacaoRequest;
import br.com.fastshop.gan.assistenciatecnica.web.dto.TriagemRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ficha técnica de assistência (RMA) — criação, triagem, orçamento e arquivamento/recuperação.
 * Ver docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md.
 */
@RestController
@RequestMapping("/api/assistencia-tecnica/fichas")
public class FichaTecnicaController {

    private final FichaTecnicaRepository fichaTecnicaRepository;
    private final LogFichaRepository logFichaRepository;
    private final CriacaoFichaService criacaoFichaService;
    private final TriagemService triagemService;
    private final OrcamentoAtService orcamentoAtService;
    private final ArquivamentoFichaService arquivamentoFichaService;

    public FichaTecnicaController(FichaTecnicaRepository fichaTecnicaRepository, LogFichaRepository logFichaRepository,
                                   CriacaoFichaService criacaoFichaService, TriagemService triagemService,
                                   OrcamentoAtService orcamentoAtService,
                                   ArquivamentoFichaService arquivamentoFichaService) {
        this.fichaTecnicaRepository = fichaTecnicaRepository;
        this.logFichaRepository = logFichaRepository;
        this.criacaoFichaService = criacaoFichaService;
        this.triagemService = triagemService;
        this.orcamentoAtService = orcamentoAtService;
        this.arquivamentoFichaService = arquivamentoFichaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FichaTecnicaResponse criar(@Valid @RequestBody CriarFichaRequest request, Authentication authentication) {
        FichaTecnica ficha = criacaoFichaService.criar(request.empresa(), request.filial(), request.codigoProduto(),
                request.numeroSerie(), request.flag(), request.motivo(), usuario(authentication));
        return FichaTecnicaResponse.de(ficha);
    }

    @GetMapping("/{id}")
    public FichaTecnicaResponse buscar(@PathVariable Long id) {
        return FichaTecnicaResponse.de(buscarOuFalhar(id));
    }

    @GetMapping("/{id}/log")
    public List<LogFichaResponse> log(@PathVariable Long id) {
        return logFichaRepository.findByFichaOrderBySequenciaDesc(buscarOuFalhar(id)).stream()
                .map(LogFichaResponse::de)
                .toList();
    }

    @PostMapping("/{id}/triagem")
    public FichaTecnicaResponse triagem(@PathVariable Long id, @Valid @RequestBody TriagemRequest request,
                                         Authentication authentication) {
        FichaTecnica ficha = buscarOuFalhar(id);
        triagemService.classificar(ficha, request.classificacao(), request.dentroRegra(), request.motivo(),
                request.usuarioComPermissaoAlterarTriagem(), usuario(authentication));
        return FichaTecnicaResponse.de(fichaTecnicaRepository.save(ficha));
    }

    @PostMapping("/{id}/orcamento")
    public FichaTecnicaResponse lancarOrcamento(@PathVariable Long id, @RequestBody ObservacaoRequest request,
                                                 Authentication authentication) {
        FichaTecnica ficha = buscarOuFalhar(id);
        orcamentoAtService.lancar(ficha, request.observacao(), usuario(authentication));
        return FichaTecnicaResponse.de(fichaTecnicaRepository.save(ficha));
    }

    @PostMapping("/{id}/orcamento/aprovar")
    public FichaTecnicaResponse aprovarOrcamento(@PathVariable Long id, Authentication authentication) {
        FichaTecnica ficha = buscarOuFalhar(id);
        orcamentoAtService.aprovar(ficha, usuario(authentication));
        return FichaTecnicaResponse.de(fichaTecnicaRepository.save(ficha));
    }

    @PostMapping("/{id}/arquivar")
    public FichaTecnicaResponse arquivar(@PathVariable Long id, @Valid @RequestBody ArquivarFichaRequest request,
                                          Authentication authentication) {
        FichaTecnica ficha = buscarOuFalhar(id);
        arquivamentoFichaService.arquivar(ficha, request.evento(), request.status(), request.observacao(),
                usuario(authentication));
        return FichaTecnicaResponse.de(fichaTecnicaRepository.save(ficha));
    }

    @PostMapping("/{id}/recuperar")
    public FichaTecnicaResponse recuperar(@PathVariable Long id, @RequestBody ObservacaoRequest request,
                                           Authentication authentication) {
        FichaTecnica ficha = buscarOuFalhar(id);
        arquivamentoFichaService.recuperar(ficha, usuario(authentication), request.observacao());
        return FichaTecnicaResponse.de(fichaTecnicaRepository.save(ficha));
    }

    private String usuario(Authentication authentication) {
        return authentication != null ? authentication.getName() : "desconhecido";
    }

    private FichaTecnica buscarOuFalhar(Long id) {
        return fichaTecnicaRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Ficha tecnica nao encontrada: " + id));
    }
}
