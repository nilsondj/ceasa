package br.com.fastshop.gan.catalogo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * O preço "gerência" nunca pode ficar abaixo do custo — equivalente a
 * {@code if bgerlim<_custo then bgerlim := int(_custo+.9)} (`revetb.prg:754-757`). Ver
 * docs-claude/business-rules/06c-custo-reposicao-preco.md, seção "revetb.prg", item 8.
 */
@Service
public class PisoAbsolutoPrecoService {

    private static final BigDecimal MEIO_INTEIRO_PARA_CIMA = new BigDecimal("0.9");

    /**
     * {@code int(_custo+.9)} — replicado literalmente, não como um {@code CEILING} comum:
     * trunca {@code custo+0,9}, então uma parte fracionária de {@code custo} menor que 0,1 é
     * descartada em vez de arredondada para cima (ex.: {@code int(100.05+0.9) = int(100.95) =
     * 100}, não 101). Não confirmado pela Fase 2 se essa imprecisão é intencional; replicado
     * exatamente como está.
     */
    public BigDecimal aplicarPiso(BigDecimal precoGerencia, BigDecimal custo) {
        if (precoGerencia.compareTo(custo) >= 0) {
            return precoGerencia;
        }
        return custo.add(MEIO_INTEIRO_PARA_CIMA).setScale(0, RoundingMode.DOWN);
    }
}
