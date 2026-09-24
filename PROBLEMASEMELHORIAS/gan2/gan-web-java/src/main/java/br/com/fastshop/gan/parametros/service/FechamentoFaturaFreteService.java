package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Validações de cabeçalho e regra de somente-consulta de uma fatura de frete — equivalente aos
 * trechos de `trans1_1` que controlam edição/fechamento da fatura. Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seções 2.3 e 2.8.
 */
@Service
public class FechamentoFaturaFreteService {

    /**
     * @param dataVencimentoJaPreenchida {@code false} na primeira vez que a data é informada —
     *                                    nesse caso a nova data também precisa ser futura, não só
     *                                    dentro da janela de 31 dias
     */
    public void validarDataVencimento(LocalDate novaDataVencimento, boolean dataVencimentoJaPreenchida) {
        if (novaDataVencimento == null) {
            throw new RegraNegocioException("Data de vencimento e obrigatoria");
        }
        LocalDate hoje = LocalDate.now();
        if (!dataVencimentoJaPreenchida && !novaDataVencimento.isAfter(hoje)) {
            throw new RegraNegocioException("Data de vencimento deve ser futura");
        }
        if (!novaDataVencimento.isBefore(hoje.plusDays(31))) {
            throw new RegraNegocioException("Data de vencimento deve ser inferior a " + hoje.plusDays(31));
        }
    }

    public void validarQuantidadeConhecimentos(Integer quantidade) {
        if (quantidade == null || quantidade <= 0) {
            throw new RegraNegocioException("Quantidade de conhecimentos deve ser maior que zero");
        }
    }

    public void validarValorFatura(BigDecimal valor) {
        if (valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("Valor total da fatura deve ser maior que zero");
        }
    }

    /**
     * Replica literalmente a condição composta de {@code trans1_1}
     * (`gan_5d.prg:38909`: {@code (lx .and. tctp->tpbaix) .or. fretes->tftctp .or.
     * !empty(fretes->tfflagctb) .or. lBloqueioLanctoFrete}) — a condição de "somente consulta"
     * não está centralizada em um único campo.
     */
    public boolean isSomenteConsulta(boolean faturaExistente, boolean tituloBaixado, boolean tituloGerado,
                                      boolean contabilizado, boolean bloqueioLancamentoTardio) {
        return (faturaExistente && tituloBaixado) || tituloGerado || contabilizado || bloqueioLancamentoTardio;
    }
}
