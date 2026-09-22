package br.com.fastshop.gan.estoque.service;

import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import br.com.fastshop.gan.estoque.repository.MovimentoEstoqueRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Conciliação de saldo — equivalente a {@code cor_est3.prg} (reconciliação em lote
 * EMOVIMTO→ESTOQ) no legado.
 * Ver docs-claude/business-rules/03a-movimentacao-fisica-estoque.md.
 *
 * <p><b>Diferença deliberada em relação ao legado:</b> esta função é puramente diagnóstica —
 * relata divergências, não as corrige automaticamente. O legado tinha um mecanismo de
 * "auto-reparo" de {@code MFUNC} corrompido dentro de {@code cor_est3.prg}; não replicado aqui,
 * pois mascarar a causa raiz de uma divergência é pior do que expor o problema para um humano
 * decidir. Também não depende de nenhuma função externa não localizada no código-fonte
 * legado — ver achado 🔴 da Fase 2 sobre {@code SelEstoq()} não ter definição em lugar nenhum do
 * checkout disponível; esta implementação recalcula o saldo inteiramente a partir dos dados que
 * o próprio sistema novo já possui.
 */
@Service
public class ConciliacaoEstoqueService {

    private final MovimentoEstoqueRepository movimentoRepository;

    public ConciliacaoEstoqueService(MovimentoEstoqueRepository movimentoRepository) {
        this.movimentoRepository = movimentoRepository;
    }

    public RelatorioConciliacao conciliar(Estoque estoque) {
        BigDecimal saldoCalculado = estoque.getQuantidadeInicial();
        for (MovimentoEstoque movimento : movimentoRepository.findByEstoque_IdOrderByDataMovimentoAsc(estoque.getId())) {
            BigDecimal delta = movimento.getTipo().incrementaSaldo()
                    ? movimento.getQuantidade()
                    : movimento.getQuantidade().negate();
            saldoCalculado = saldoCalculado.add(delta);
        }

        BigDecimal saldoRegistrado = estoque.getQuantidadeAtual();
        BigDecimal diferenca = saldoRegistrado.subtract(saldoCalculado);
        boolean divergente = diferenca.compareTo(BigDecimal.ZERO) != 0;

        return new RelatorioConciliacao(estoque.getId(), saldoRegistrado, saldoCalculado, diferenca, divergente);
    }

    /** Compara o {@code TipoMovimento} de um lançamento contra o esperado, para uso em telas de
     *  auditoria — não faz nenhuma correção automática (ver nota da classe). */
    public boolean tipoMovimentoConsistente(MovimentoEstoque movimento, TipoMovimento tipoEsperado) {
        return movimento.getTipo() == tipoEsperado;
    }

    public record RelatorioConciliacao(
            Long estoqueId,
            BigDecimal saldoRegistrado,
            BigDecimal saldoCalculadoDosMovimentos,
            BigDecimal diferenca,
            boolean divergente
    ) {
    }
}
