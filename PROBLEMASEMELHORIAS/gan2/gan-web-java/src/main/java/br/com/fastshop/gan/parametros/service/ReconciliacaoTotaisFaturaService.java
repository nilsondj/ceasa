package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.ResultadoReconciliacaoTotaisFatura;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Reconcilia os totais oficiais de uma fatura de frete — equivalente à proteção de
 * {@code sffillDoccobArray()}: os totais oficiais (`TFQTDC`/`TFVLRFAT`) são sempre o **maior
 * valor** entre o que está gravado no cabeçalho e o que foi recalculado a partir dos
 * conhecimentos já lançados, protegendo contra dessincronização entre cabeçalho e detalhe. Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2.3.
 */
@Service
public class ReconciliacaoTotaisFaturaService {

    public ResultadoReconciliacaoTotaisFatura reconciliar(int quantidadeGravada, int quantidadeRecalculada,
                                                           BigDecimal valorGravado, BigDecimal valorRecalculado) {
        int quantidadeOficial = Math.max(quantidadeGravada, quantidadeRecalculada);
        BigDecimal valorOficial = valorGravado.max(valorRecalculado);
        return new ResultadoReconciliacaoTotaisFatura(quantidadeOficial, valorOficial);
    }
}
