package br.com.fastshop.gan.trocas.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import br.com.fastshop.gan.trocas.service.OrdemColetaService;
import br.com.fastshop.gan.trocas.web.dto.OrdemColetaRequest;
import br.com.fastshop.gan.trocas.web.dto.OrdemColetaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Geração e cancelamento de Ordem de Retirada de Mercadoria — equivalente a {@code gera_orm()}
 * e {@code cancela_orm.prg}. Ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md.
 */
@RestController
@RequestMapping("/api/trocas/{trocaId}/ordens-coleta")
public class OrdemColetaController {

    private final OrdemColetaService ordemColetaService;
    private final TrocaRepository trocaRepository;

    public OrdemColetaController(OrdemColetaService ordemColetaService, TrocaRepository trocaRepository) {
        this.ordemColetaService = ordemColetaService;
        this.trocaRepository = trocaRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrdemColetaResponse gerar(@PathVariable Long trocaId, @Valid @RequestBody OrdemColetaRequest request) {
        Troca troca = trocaRepository.findById(trocaId)
                .orElseThrow(() -> new RegraNegocioException("Ficha de troca não encontrada: " + trocaId));
        OrdemColeta ordem = ordemColetaService.gerar(troca, request.cliente(), request.enderecoColeta(),
                request.transportadora(), request.frotaPropria());
        return OrdemColetaResponse.de(ordem);
    }

    @PostMapping("/{ordemId}/cancelamento")
    public OrdemColetaResponse cancelar(@PathVariable Long trocaId, @PathVariable Long ordemId,
                                         Authentication authentication) {
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        return OrdemColetaResponse.de(ordemColetaService.cancelarPorId(ordemId, usuario));
    }
}
