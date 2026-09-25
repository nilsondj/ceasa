package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.FormaAplicacaoRebate;
import org.springframework.stereotype.Service;

/**
 * Equivalente à derivação de {@code JCPG} a partir de {@code BFORM} na geração automática de Nota
 * de Débito (`gan_23f.prg:15941-15951`). Ver
 * docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 4.3.
 */
@Service
public class FormaAplicacaoRebateService {

    public String condicaoPagamentoNotaDebito(FormaAplicacaoRebate forma) {
        return switch (forma) {
            case DEPOSITO -> "01";
            case APLICAVEL_DUPLICATA -> "02";
            case PRODUTO_PEDIDO -> "04";
            case NF_SERVICO -> "05";
        };
    }
}
