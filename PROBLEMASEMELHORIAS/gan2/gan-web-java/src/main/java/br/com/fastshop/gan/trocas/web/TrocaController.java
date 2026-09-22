package br.com.fastshop.gan.trocas.web;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.domain.TrocaItem;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import br.com.fastshop.gan.trocas.service.AprovacaoTrocaService;
import br.com.fastshop.gan.trocas.service.ContextoAvaliacao;
import br.com.fastshop.gan.trocas.service.TrocaService;
import br.com.fastshop.gan.trocas.web.dto.AbrirTrocaRequest;
import br.com.fastshop.gan.trocas.web.dto.AprovacaoRequest;
import br.com.fastshop.gan.trocas.web.dto.AvaliacaoRequest;
import br.com.fastshop.gan.trocas.web.dto.ItemTrocaRequest;
import br.com.fastshop.gan.trocas.web.dto.ItemTrocaResponse;
import br.com.fastshop.gan.trocas.web.dto.NumeroSerieRequest;
import br.com.fastshop.gan.trocas.web.dto.TrocaResponse;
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

/**
 * Abertura, itens, avaliação e aprovação da ficha de troca/devolução/cancelamento —
 * equivalente ao "checklist" de tela de {@code trocas.prg}. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md.
 */
@RestController
@RequestMapping("/api/trocas")
public class TrocaController {

    private final TrocaService trocaService;
    private final AprovacaoTrocaService aprovacaoTrocaService;
    private final TrocaRepository trocaRepository;
    private final EmpresaRepository empresaRepository;

    public TrocaController(TrocaService trocaService, AprovacaoTrocaService aprovacaoTrocaService,
                            TrocaRepository trocaRepository, EmpresaRepository empresaRepository) {
        this.trocaService = trocaService;
        this.aprovacaoTrocaService = aprovacaoTrocaService;
        this.trocaRepository = trocaRepository;
        this.empresaRepository = empresaRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrocaResponse abrir(@Valid @RequestBody AbrirTrocaRequest request) {
        Empresa empresa = empresaRepository.findById(new EmpresaId(request.empresaCodigo(), request.empresaFilial()))
                .orElseThrow(() -> new RegraNegocioException("Empresa/filial não encontrada"));

        Troca troca = trocaService.abrirFicha(empresa, request.nfNumero(), request.nfSerie(), request.nfFilial(),
                request.nfDataEmissao(), request.nfDataExpedicao(), request.nfDataEntrega(),
                request.codigoCliente(), request.subtipo(), request.notaFiscalFba());
        return TrocaResponse.de(troca);
    }

    @GetMapping("/{id}")
    public TrocaResponse buscar(@PathVariable Long id) {
        return TrocaResponse.de(buscarOuFalhar(id));
    }

    @PostMapping("/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemTrocaResponse adicionarItem(@PathVariable Long id, @Valid @RequestBody ItemTrocaRequest request) {
        Troca troca = buscarOuFalhar(id);
        TrocaItem item = trocaService.adicionarItem(troca, request.codigoProduto(), request.valorUnitario(),
                request.quantidade(), request.quantidadeOriginalNf());
        return ItemTrocaResponse.de(item);
    }

    @PostMapping("/{id}/numeros-serie")
    @ResponseStatus(HttpStatus.CREATED)
    public void capturarNumeroSerie(@PathVariable Long id, @Valid @RequestBody NumeroSerieRequest request,
                                     Authentication authentication) {
        Troca troca = buscarOuFalhar(id);
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        trocaService.capturarNumeroSerie(troca, request.codigoProduto(), request.numeroSerie(), usuario);
    }

    @PostMapping("/{id}/avaliacao")
    public TrocaResponse avaliar(@PathVariable Long id, @RequestBody AvaliacaoRequest request) {
        Troca troca = buscarOuFalhar(id);
        troca.setMotivoCodigo(request.motivoCodigo());
        troca.setOcorrenciaCodigo(request.ocorrenciaCodigo());
        troca.getAvaliacao().setLacrado(request.lacrado());
        troca.getAvaliacao().setEmbalagemCompleta(request.embalagemCompleta());
        troca.getAvaliacao().setCompleto(request.completo());
        troca.getAvaliacao().setAvariado(request.avariado());
        troca.getAvaliacao().setUsado(request.usado());
        troca.getAvaliacao().setDefeitoFuncional(request.defeitoFuncional());

        ContextoAvaliacao contexto = new ContextoAvaliacao(request.isListaCasamento(), request.retiradoPorConvidados(),
                request.produtoNoEstadoSemDefeitoConfirmado(), request.trocaParcial(), request.nfMesmoDia(),
                request.linhaBranca(), request.notaTipoRu());

        return TrocaResponse.de(trocaService.avaliar(troca, contexto));
    }

    @PostMapping("/{id}/aprovacao")
    public TrocaResponse aprovar(@PathVariable Long id, @Valid @RequestBody AprovacaoRequest request,
                                  Authentication authentication) {
        Troca troca = buscarOuFalhar(id);
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        aprovacaoTrocaService.aprovar(troca, request.grupoUsuario(), usuario, request.diasDesdeAberturaDaNf(),
                request.condicaoPagamentoRestrita());
        return TrocaResponse.de(trocaRepository.save(troca));
    }

    @PostMapping("/{id}/finalizar")
    public TrocaResponse finalizar(@PathVariable Long id) {
        return TrocaResponse.de(trocaService.finalizar(buscarOuFalhar(id)));
    }

    private Troca buscarOuFalhar(Long id) {
        return trocaRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Ficha de troca não encontrada: " + id));
    }
}
