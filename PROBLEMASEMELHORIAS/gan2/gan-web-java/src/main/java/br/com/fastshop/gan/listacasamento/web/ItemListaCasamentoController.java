package br.com.fastshop.gan.listacasamento.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ResultadoValidacaoAf;
import br.com.fastshop.gan.listacasamento.repository.ItemListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.service.AutorizacaoFaturamentoService;
import br.com.fastshop.gan.listacasamento.service.EfetivacaoAfService;
import br.com.fastshop.gan.listacasamento.web.dto.EfetivarAfRequest;
import br.com.fastshop.gan.listacasamento.web.dto.ValidarDevolucaoRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Autorização de Faturamento (AF) de item de Lista de Casamento — equivalente a {@code lstPodeAFDEV()}/{@code EfetivarAF()}. */
@RestController
@RequestMapping("/api/lista-casamento/itens")
public class ItemListaCasamentoController {

    private final AutorizacaoFaturamentoService autorizacaoFaturamentoService;
    private final EfetivacaoAfService efetivacaoAfService;
    private final ItemListaCasamentoRepository repository;

    public ItemListaCasamentoController(AutorizacaoFaturamentoService autorizacaoFaturamentoService,
                                         EfetivacaoAfService efetivacaoAfService,
                                         ItemListaCasamentoRepository repository) {
        this.autorizacaoFaturamentoService = autorizacaoFaturamentoService;
        this.efetivacaoAfService = efetivacaoAfService;
        this.repository = repository;
    }

    @PostMapping("/{id}/validar-af")
    public ResultadoValidacaoAf validarAf(@PathVariable Long id) {
        return autorizacaoFaturamentoService.validarParaAf(buscarOuFalhar(id));
    }

    @PostMapping("/{id}/validar-devolucao")
    public void validarDevolucao(@PathVariable Long id, @Valid @RequestBody ValidarDevolucaoRequest request) {
        autorizacaoFaturamentoService.validarParaDevolucao(buscarOuFalhar(id), request.filialDesativada(),
                request.nfAprovadaSefazOuContingencia());
    }

    @PostMapping("/{id}/efetivar-af")
    public ItemListaCasamento efetivarAf(@PathVariable Long id, @Valid @RequestBody EfetivarAfRequest request) {
        ItemListaCasamento item = buscarOuFalhar(id);
        efetivacaoAfService.efetivar(item, request.disponibilidadeEntregaInstala(), request.disponibilidadePack(),
                request.produtoForaDeLinha(), request.numeroAf(), request.origem(), request.dataEntrega());
        return repository.save(item);
    }

    @PostMapping("/{id}/cancelar-af-pelos-noivos")
    public ItemListaCasamento cancelarPelosNoivos(@PathVariable Long id) {
        ItemListaCasamento item = buscarOuFalhar(id);
        efetivacaoAfService.cancelarPelosNoivos(item);
        return repository.save(item);
    }

    private ItemListaCasamento buscarOuFalhar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Item de lista de casamento nao encontrado: " + id));
    }
}
