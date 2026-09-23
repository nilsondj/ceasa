package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.StatusCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code RetStatusCred} (`ganlib3.prg:48807-48928`) — calcula o estado do crédito
 * dinamicamente a cada consulta, sem persistir um campo de status. Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 */
@Service
public class StatusCreditoService {

    public StatusCredito calcular(TituloReceber titulo, Optional<LiberacaoCredito> liberacao) {
        if (titulo.isBaixado()) {
            return StatusCredito.BAIXADO;
        }
        return liberacao.isPresent() ? StatusCredito.LIBERADO : StatusCredito.A_LIBERAR;
    }
}
