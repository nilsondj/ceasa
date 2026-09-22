package br.com.fastshop.gan.catalogo.domain;

import java.math.BigDecimal;

/**
 * Um componente de um produto tipo conjunto/kit (MAT.MTIP=="A"), para o cálculo agregado de
 * custo em {@code CustoConjuntoService} — equivalente a uma linha de {@code ECADSTRU} lida
 * dentro da função {@code ccj()} (`rpreco.prg:4180-4267`, idêntica em `rcusto.prg:2154-2279`).
 *
 * @param custoPresente     custo "presente" do componente (MAT.MVPREP)
 * @param custoAvp          custo "a valor presente" do componente (MAT.MVPREP_AVP)
 * @param custoComJuros      custo "com juros" do componente (MAT.MREPS)
 * @param quantidadeAplicada quantidade do componente dentro do kit (ECADSTRU.SAPL) — linhas com
 *                           quantidade ≤ 0 devem ser filtradas pelo chamador antes de agregar,
 *                           mesma regra do legado (`rpreco.prg:4204-4207`)
 */
public record ComponenteConjunto(
        BigDecimal custoPresente,
        BigDecimal custoAvp,
        BigDecimal custoComJuros,
        BigDecimal quantidadeAplicada
) {
}
