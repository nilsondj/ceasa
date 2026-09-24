package br.com.fastshop.gan.listacasamento.homologacao.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Apuração de cubagem de um produto — equivalente à regra consistente entre
 * {@code apura_cub_estoque.prg}/{@code Apura_Cub_Estoque_NEW()} e {@code checkcub.prg}
 * (`roadshow_calc1`). Ver
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 3.1.
 *
 * <p>Dimensão física (`MAT->MLARG2/MALT2/MPROF2`) tem prioridade; {@code EFHPROD->HCUB2} (fallback
 * da ficha de homologação) só é usado quando a dimensão física é exatamente zero.
 *
 * <p><b>Não portado</b>: o cálculo de cubagem específico de Lista de Casamento em
 * `ganlib3.prg:1010-1018` (dentro de `EfetivarAF`) — a Fase 2 identifica esse trecho como código
 * morto (variáveis reinicializadas a cada iteração do laço, resultado nunca lido depois), então
 * não há comportamento real a replicar ali.
 */
@Service
public class CubagemService {

    /**
     * @param larguraMm/alturaMm/profundidadeMm dimensões físicas cadastradas em {@code MAT}, em
     *                                            milímetros
     * @param cubagemFichaHomologacao {@code EFHPROD->HCUB2} — usado apenas como fallback
     */
    public BigDecimal calcular(BigDecimal larguraMm, BigDecimal alturaMm, BigDecimal profundidadeMm,
                                BigDecimal cubagemFichaHomologacao, BigDecimal quantidade) {
        BigDecimal cubagemFisica = larguraMm.multiply(alturaMm).multiply(profundidadeMm)
                .divide(new BigDecimal("1000000000"), 6, RoundingMode.HALF_UP);
        if (cubagemFisica.signum() != 0) {
            return cubagemFisica.multiply(quantidade);
        }
        return cubagemFichaHomologacao.multiply(quantidade);
    }
}
