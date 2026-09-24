package br.com.fastshop.gan.rh.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.rh.domain.SaldoPontosVendedor;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Extrato de pontos de campanha do vendedor (Match Point/Sony/Clube) — equivalente ao lançamento
 * manual de {@code gan_abce.prg} (ganho) e aos dois caminhos de débito no PDV pela tabela de
 * preço {@code "66"} (`gan_23f.prg`/`caixa_lib.prg`). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 2.
 *
 * <p><b>Correção deliberada (achado 🔴 da Fase 2, §2.5, ponto de validação humana #6)</b>: o
 * legado tem <b>dois</b> caminhos de código independentes que debitam {@code HPUSADO}:
 * <ul>
 *   <li>Caminho A ({@code gan_23f.prg:27162-27187}, disparado ao imprimir a NF) — checa saldo
 *       antes de debitar, mas tem uma via de "sobra" para {@code HPUS_NATAL} que, na prática, não
 *       impede saldo negativo quando {@code HPGNATAL} está zerado (sempre está, ver Javadoc de
 *       {@link SaldoPontosVendedor}).</li>
 *   <li>Caminho B ({@code AtuMatchPoint}, `caixa_lib.prg:19880-19912`, disparado no fechamento do
 *       pedido) — <b>não valida saldo algum</b>, soma incondicionalmente ao usado, podendo deixar
 *       o saldo negativo sem qualquer alerta.</li>
 * </ul>
 * Esta reescrita substitui os dois caminhos por um único método, {@link #debitarPontos}, que
 * <b>sempre</b> valida saldo suficiente antes de debitar — não há mais um caminho "sem gate"
 * coexistindo com um caminho "com gate", exatamente a correção que o próprio ponto de validação
 * humana da Fase 2 já sugeria como direção provável.
 */
@Service
public class PontosVendedorService {

    /**
     * Lançamento manual de pontos ganhos (Sony/Clube) — equivalente ao fluxo de inclusão de
     * {@code gan_abce.prg:26110-26126}.
     *
     * @throws RegraNegocioException se {@code quantidade} não for positiva
     */
    public void lancarGanho(SaldoPontosVendedor saldo, BigDecimal quantidade) {
        if (quantidade == null || quantidade.signum() <= 0) {
            throw new RegraNegocioException("Quantidade de pontos a lancar deve ser positiva");
        }
        saldo.setTotalGanho(saldo.getTotalGanho().add(quantidade));
    }

    /**
     * Baixa manual de pontos — equivalente a {@code HPBXMANUAL} (`gan_abce.prg:26127-26138`).
     * Consolidada aqui como um débito comum, sujeito à mesma validação de saldo de
     * {@link #debitarPontos}.
     */
    public void baixarManualmente(SaldoPontosVendedor saldo, BigDecimal quantidade) {
        debitarPontos(saldo, quantidade);
    }

    /**
     * Débito de pontos usados numa venda com desconto tabela {@code "66"} — único ponto de
     * entrada para os dois caminhos legados unificados (ver correção deliberada na Javadoc da
     * classe).
     *
     * @throws RegraNegocioException se {@code valor} não for positivo, ou se o saldo disponível
     *         for insuficiente
     */
    public void debitarPontos(SaldoPontosVendedor saldo, BigDecimal valor) {
        if (valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("Valor a debitar deve ser positivo");
        }
        BigDecimal saldoDisponivel = saldo.saldoDisponivel();
        if (saldoDisponivel.compareTo(valor) < 0) {
            throw new RegraNegocioException(
                    "Preco do produto e maior que saldo de pontos do vendedor !!! (saldo: " + saldoDisponivel + ")");
        }
        saldo.setTotalUsado(saldo.getTotalUsado().add(valor));
    }
}
