package br.com.fastshop.gan.normativos.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.normativos.domain.NormaInterna;
import br.com.fastshop.gan.normativos.repository.NormaInternaRepository;
import br.com.fastshop.gan.normativos.service.AprovacaoNormaService;
import br.com.fastshop.gan.normativos.web.dto.AtualizarDatasRequest;
import br.com.fastshop.gan.normativos.web.dto.AutorizacaoRequest;
import br.com.fastshop.gan.normativos.web.dto.CriarNormaRequest;
import br.com.fastshop.gan.normativos.web.dto.EncaminharAprovadoresRequest;
import br.com.fastshop.gan.normativos.web.dto.NormaResponse;
import br.com.fastshop.gan.normativos.web.dto.VotoRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Circulares/Boletins Normativos — equivalente às rotinas {@code rg_1} a {@code rg_11}. */
@RestController
@RequestMapping("/api/normativos/normas")
public class NormaInternaController {

    private final NormaInternaRepository repository;
    private final AprovacaoNormaService service;

    public NormaInternaController(NormaInternaRepository repository, AprovacaoNormaService service) {
        this.repository = repository;
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NormaResponse criar(@Valid @RequestBody CriarNormaRequest request) {
        NormaInterna norma = new NormaInterna();
        norma.setTipo(request.tipo());
        norma.setTitulo(request.titulo());
        norma.setObjetivo(request.objetivo());
        norma.setTexto(request.texto());
        norma.setAutor(request.autor());
        return NormaResponse.de(repository.save(norma));
    }

    @GetMapping("/{id}")
    public NormaResponse buscar(@PathVariable Long id) {
        return NormaResponse.de(buscarOuFalhar(id));
    }

    @PostMapping("/{id}/enviar-excelencia")
    public NormaResponse enviarExcelencia(@PathVariable Long id, Authentication authentication) {
        NormaInterna norma = buscarOuFalhar(id);
        service.enviarParaExcelenciaOperacional(norma, usuario(authentication));
        return NormaResponse.de(repository.save(norma));
    }

    @PostMapping("/{id}/encaminhar-aprovadores")
    public NormaResponse encaminharAprovadores(@PathVariable Long id,
                                                @Valid @RequestBody EncaminharAprovadoresRequest request) {
        NormaInterna norma = buscarOuFalhar(id);
        service.encaminharParaAprovadoresTecnicos(norma, request.nomesAprovadores(), request.usuarioExcelenciaOperacional());
        return NormaResponse.de(repository.save(norma));
    }

    @PostMapping("/{id}/votar")
    public NormaResponse votar(@PathVariable Long id, @Valid @RequestBody VotoRequest request) {
        NormaInterna norma = buscarOuFalhar(id);
        service.votar(norma, request.nomeAprovador(), request.aprovado());
        return NormaResponse.de(repository.save(norma));
    }

    @PostMapping("/{id}/reabrir")
    public NormaResponse reabrir(@PathVariable Long id, @RequestBody AutorizacaoRequest request) {
        NormaInterna norma = buscarOuFalhar(id);
        service.reabrirParaNovaEdicao(norma, request.usuarioAutorizado());
        return NormaResponse.de(repository.save(norma));
    }

    @PostMapping("/{id}/datas")
    public NormaResponse atualizarDatas(@PathVariable Long id, @RequestBody AtualizarDatasRequest request) {
        NormaInterna norma = buscarOuFalhar(id);
        service.atualizarDatasVigenciaDivulgacao(norma, request.dataVigencia(), request.dataDivulgacao(),
                request.usuarioAutorizado());
        return NormaResponse.de(repository.save(norma));
    }

    private String usuario(Authentication authentication) {
        return authentication != null ? authentication.getName() : "desconhecido";
    }

    private NormaInterna buscarOuFalhar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Norma nao encontrada: " + id));
    }
}
