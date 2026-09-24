package br.com.fastshop.gan.listacasamento.integracao.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import br.com.fastshop.gan.listacasamento.integracao.service.GravaStatusAfService;
import br.com.fastshop.gan.listacasamento.integracao.web.dto.RegistrarStatusAfRequest;
import br.com.fastshop.gan.listacasamento.repository.ItemListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fila {@code LSTSTATUS} — consulta de pendentes e registro manual de evento. O envio efetivo
 * ({@code EnvioStatusAfService}) e o fluxo Site→GAN ({@code CapturaAfService}) dependem de portas
 * externas sem bean Spring nesta versão e por isso não são expostos aqui — ver README.
 */
@RestController
@RequestMapping("/api/lista-casamento")
public class RegistroStatusAfController {

    private final RegistroStatusAfRepository registroStatusAfRepository;
    private final ItemListaCasamentoRepository itemRepository;
    private final ListaCasamentoRepository listaRepository;
    private final GravaStatusAfService gravaStatusAfService;

    public RegistroStatusAfController(RegistroStatusAfRepository registroStatusAfRepository,
                                       ItemListaCasamentoRepository itemRepository,
                                       ListaCasamentoRepository listaRepository,
                                       GravaStatusAfService gravaStatusAfService) {
        this.registroStatusAfRepository = registroStatusAfRepository;
        this.itemRepository = itemRepository;
        this.listaRepository = listaRepository;
        this.gravaStatusAfService = gravaStatusAfService;
    }

    @GetMapping("/status-af/pendentes")
    public List<RegistroStatusAf> pendentes() {
        return registroStatusAfRepository.findByEnviadoFalseOrderByDataCriacaoAsc();
    }

    @PostMapping("/itens/{id}/status-af")
    public RegistroStatusAf registrar(@PathVariable Long id, @Valid @RequestBody RegistrarStatusAfRequest request) {
        ItemListaCasamento item = itemRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Item de lista de casamento nao encontrado: " + id));
        ListaCasamento lista = listaRepository.findById(item.getLista().getId())
                .orElseThrow(() -> new RegraNegocioException("Lista de casamento nao encontrada"));
        StatusEventoAf status = StatusEventoAf.porCodigo(request.codigoStatus());
        return gravaStatusAfService.registrar(item, lista, status);
    }
}
