package br.com.fastshop.gan.listacasamento.homologacao.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.homologacao.domain.FichaHomologacao;
import br.com.fastshop.gan.listacasamento.homologacao.domain.TipoAprovacaoFicha;
import br.com.fastshop.gan.listacasamento.homologacao.repository.FichaHomologacaoRepository;
import br.com.fastshop.gan.listacasamento.homologacao.service.AprovacaoFichaHomologacaoService;
import br.com.fastshop.gan.listacasamento.homologacao.web.dto.AprovarFichaRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Aprovação da Ficha de Homologação de Produto — equivalente ao bloco {@code xmn==6} de {@code est1_2()}. */
@RestController
@RequestMapping("/api/lista-casamento/fichas-homologacao")
public class FichaHomologacaoController {

    private final AprovacaoFichaHomologacaoService aprovacaoFichaHomologacaoService;
    private final FichaHomologacaoRepository repository;

    public FichaHomologacaoController(AprovacaoFichaHomologacaoService aprovacaoFichaHomologacaoService,
                                       FichaHomologacaoRepository repository) {
        this.aprovacaoFichaHomologacaoService = aprovacaoFichaHomologacaoService;
        this.repository = repository;
    }

    @PostMapping("/{id}/aprovar")
    public FichaHomologacao aprovar(@PathVariable Long id, @Valid @RequestBody AprovarFichaRequest request,
                                     Authentication authentication) {
        FichaHomologacao ficha = buscarOuFalhar(id);
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        if (request.tipo() == TipoAprovacaoFicha.CONTABIL) {
            aprovacaoFichaHomologacaoService.aprovarContabil(ficha, usuario, request.autorizado(), request.mdmAtivo(),
                    request.camposObrigatoriosPreenchidos(), Boolean.TRUE.equals(request.incentivoMpDoBem()));
        } else {
            aprovacaoFichaHomologacaoService.aprovar(ficha, request.tipo(), usuario, request.autorizado(),
                    request.mdmAtivo(), request.camposObrigatoriosPreenchidos());
        }
        return repository.save(ficha);
    }

    private FichaHomologacao buscarOuFalhar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Ficha de homologacao nao encontrada: " + id));
    }
}
