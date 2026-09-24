package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.MovimentoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.SaldoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.VesTerceiro;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Saldo de estoque de terceiros (consignação) — equivalente ao par {@code ETERCMOV}
 * (movimentos) / {@code ETERC} (saldo) e ao motor de reconciliação {@code conf_terc.prg}. Ver
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 4.
 *
 * <p><b>Correção estrutural deliberada</b>: a própria Fase 2 observa que {@code ETERC} é uma
 * "tabela de saldo derivado, sempre recalculável a partir de ETERCMOV" e recomenda que a
 * reescrita a trate como projeção, não como estado gravado por lógica imperativa espalhada em
 * múltiplos pontos (o job batch {@code conf_terc.prg} <i>e</i>, de forma redundante, o
 * cancelamento interativo em {@code canc_dev.prg}). Esta reescrita segue essa recomendação:
 * {@link #recalcular} sempre soma o resultado a partir da lista completa de movimentos, nunca
 * aplica um incremento/decremento sobre um saldo já persistido. Isso também evita por construção
 * o achado 🔴 da Fase 2 sobre um possível bug de cálculo de {@code RVAL} no cancelamento em
 * ambiente Oracle (`canc_dev.prg:2551-2554`, mistura de acesso a `hReg`/`etercmov->` que pode
 * reposicionar o cursor errado durante um `UPDATE` incremental) — não há incremento a calcular,
 * então essa classe de bug não pode ocorrer aqui.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: a deduplicação de movimentos duplicados
 * (`aBugs`, achado "dado sujo" da Fase 2) é responsabilidade de quem monta a lista de
 * {@link MovimentoTerceiro} — este serviço assume que a lista já está livre de duplicatas.
 */
@Service
public class SaldoTerceiroService {

    /**
     * Recalcula o saldo do zero a partir de todos os movimentos ativos — equivalente ao passe de
     * limpeza de {@code conf_terc.prg} que soma {@code ETERCMOV} por chave (`conf_terc.prg:736-956`).
     */
    public SaldoTerceiro recalcular(List<MovimentoTerceiro> movimentos) {
        BigDecimal quantidade = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        for (MovimentoTerceiro movimento : movimentos) {
            int sinal = movimento.ves() == VesTerceiro.ENTRADA ? 1 : -1;
            quantidade = quantidade.add(movimento.quantidade().multiply(BigDecimal.valueOf(sinal)));
            valor = valor.add(movimento.valor().multiply(BigDecimal.valueOf(sinal)));
        }
        return new SaldoTerceiro(quantidade, valor);
    }

    /**
     * Equivalente a {@code ves with if(ecadmov->tfunc=="E","S","E")} (`conf_terc.prg:141`) — ver
     * achado da Fase 2 documentado na Javadoc de {@link VesTerceiro}.
     *
     * @param documentoEhEntradaParaFastShop {@code true} quando {@code ECADMOV->TFUNC == "E"}
     *                                        (o documento é uma entrada de estoque para a Fast
     *                                        Shop, ex. uma compra)
     */
    public VesTerceiro inverterDeTfunc(boolean documentoEhEntradaParaFastShop) {
        return documentoEhEntradaParaFastShop ? VesTerceiro.SAIDA : VesTerceiro.ENTRADA;
    }

    /**
     * @return {@code true} se, após remover todos os movimentos associados a uma chave (ex.:
     *         cancelamento de um documento), não sobra nenhum movimento — equivalente à regra do
     *         legado que deleta a linha de saldo de {@code ETERC} quando {@code v3==0}
     *         (`conf_terc.prg`, passe de limpeza)
     */
    public boolean deveExcluirLinhaDeSaldo(List<MovimentoTerceiro> movimentosRestantes) {
        return movimentosRestantes.isEmpty();
    }
}
