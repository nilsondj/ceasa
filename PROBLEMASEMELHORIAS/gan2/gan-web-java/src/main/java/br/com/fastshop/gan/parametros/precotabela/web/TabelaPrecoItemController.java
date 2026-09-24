package br.com.fastshop.gan.parametros.precotabela.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.precotabela.domain.ContextoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.ResultadoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import br.com.fastshop.gan.parametros.precotabela.repository.TabelaPrecoItemRepository;
import br.com.fastshop.gan.parametros.precotabela.service.RecalculoPrecoService;
import br.com.fastshop.gan.parametros.precotabela.web.dto.RecalcularPrecoRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code FTABPR} — consulta e recálculo pontual (equivalente a {@code rtabelaE}). */
@RestController
@RequestMapping("/api/parametros/tabela-preco")
public class TabelaPrecoItemController {

    private final TabelaPrecoItemRepository repository;
    private final RecalculoPrecoService recalculoPrecoService;

    public TabelaPrecoItemController(TabelaPrecoItemRepository repository, RecalculoPrecoService recalculoPrecoService) {
        this.repository = repository;
        this.recalculoPrecoService = recalculoPrecoService;
    }

    @GetMapping("/{bnum}/{bfilial}")
    public List<TabelaPrecoItem> listarPorTabela(@PathVariable String bnum, @PathVariable String bfilial) {
        return repository.findByBnumAndBfilial(bnum, bfilial);
    }

    @PostMapping("/{id}/recalcular")
    public TabelaPrecoItem recalcular(@PathVariable Long id, @Valid @RequestBody RecalcularPrecoRequest request) {
        TabelaPrecoItem item = repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Item de tabela de preco nao encontrado: " + id));
        ContextoRecalculoPreco ctx = new ContextoRecalculoPreco(request.custoReposicao(), request.comissaoVendedor(),
                request.aliquotaIcms(), request.percentualPis(), request.percentualCofins(), request.percentualBljp(),
                request.percentualBlja(), request.percentualBadm(), request.percentualGanho(),
                request.percentualAdicional(), request.taxaJurosPeriodo(), request.taxaPromocional(), request.nProc(),
                request.tabelaDeLoja(), request.lote(), request.aprovadorLogado());
        ResultadoRecalculoPreco resultado = recalculoPrecoService.recalcular(item, ctx);
        if (resultado.deveSerExcluido()) {
            repository.delete(item);
            throw new RegraNegocioException("Preco excluido: " + resultado.motivoExclusao());
        }
        return repository.save(item);
    }
}
