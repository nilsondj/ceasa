package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Os três comportamentos de arredondamento fiscal que coexistem no legado, cada um replicado
 * exatamente onde o legado o usa — ver docs-claude/business-rules/02b-calculo-impostos-nfe.md,
 * seção 11 ("Arredondamento — Regra Crítica para Compliance").
 *
 * <p><b>Decisão de design — por que três métodos, não um só</b>: a Fase 2 documenta um caso real
 * de rejeição de NFe pela SEFAZ (`PR34375`, `ganlib6.prg:8690-8691`) causado por inconsistência
 * entre esses comportamentos dentro da mesma função de cálculo, e recomenda explicitamente
 * <b>não</b> normalizar os três num só sem validação linha a linha com o time fiscal — "replicar
 * exatamente {@code MyRound} como truncamento em todo ponto onde o legado o usa, e usar
 * arredondamento padrão apenas onde o legado usa {@code Round}". Esta classe torna essa escolha
 * explícita e testável por fórmula, em vez de escondida atrás de uma única política global.
 */
@Service
public class ArredondamentoFiscalService {

    private static final BigDecimal LIMIAR_TRUNCAMENTO_ALIQUOTA = new BigDecimal("0.02");

    /**
     * {@code Round(nValor, nCasas)} — arredondamento matemático padrão (round-half-up). Usado na
     * maior parte do código fora do bloco de ICMS/ICMS-ST.
     */
    public BigDecimal arredondarPadrao(BigDecimal valor, int casas) {
        return valor.setScale(casas, RoundingMode.HALF_UP);
    }

    /**
     * {@code MyRound(nValor, nCasas)} (`ganlib1.prg:42152-42157`) — <b>não é arredondamento, é
     * truncamento</b>: descarta as casas decimais excedentes sem arredondar
     * ({@code MyRound(1.239, 2) == 1.23}, não {@code 1.24}). Usada na maior parte dos cálculos de
     * ICMS e ICMS-ST deste domínio.
     */
    public BigDecimal truncar(BigDecimal valor, int casas) {
        return valor.setScale(casas, RoundingMode.DOWN);
    }

    /**
     * {@code Round_Tx(nValor)} (`ganlib3.prg:34291-34299`) — regra de negócio explícita do
     * departamento fiscal ("máximo autorizado a aproximar em aproximação: até 0.02"): arredonda
     * para 2 casas com {@link #arredondarPadrao}; se a parte fracionária resultante for
     * {@code <= 0.02}, trunca para o inteiro abaixo. Usada apenas para a alíquota efetiva em
     * cenários de redução/ampliação de base de ICMS.
     */
    public BigDecimal arredondarAliquota(BigDecimal valorOriginal) {
        BigDecimal arredondado = arredondarPadrao(valorOriginal, 2);
        BigDecimal parteInteira = arredondado.setScale(0, RoundingMode.DOWN);
        BigDecimal parteFracionaria = arredondado.subtract(parteInteira);
        if (parteFracionaria.compareTo(LIMIAR_TRUNCAMENTO_ALIQUOTA) <= 0) {
            return parteInteira;
        }
        return arredondado;
    }
}
