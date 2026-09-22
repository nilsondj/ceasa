package br.com.fastshop.gan.catalogo.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.domain.ComponenteConjunto;
import br.com.fastshop.gan.catalogo.domain.CustoConjuntoResultado;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Custo de um produto tipo conjunto/kit — equivalente à função {@code ccj()}
 * (`rpreco.prg:4180-4267`, idêntica em `rcusto.prg:2154-2279`): quando o produto é um conjunto
 * (MAT.MTIP=="A"), nenhuma variante de custo vem de compra direta — é a soma ponderada dos
 * custos de cada componente pela sua quantidade aplicada no kit. Ver
 * docs-claude/business-rules/06c-custo-reposicao-preco.md, seção "Kit/conjunto — custo é soma
 * ponderada dos componentes".
 */
@Service
public class CustoConjuntoService {

    private static final int ESCALA = 2;

    /**
     * @param componentes linhas de {@code ECADSTRU} do kit já filtradas para
     *                    {@code quantidadeAplicada > 0} (o legado exclui linhas com
     *                    {@code SAPL<=0} do cadastro antes de calcular — replicar esse filtro
     *                    é responsabilidade do chamador, que tem acesso à estrutura completa)
     * @throws RegraNegocioException se a lista de componentes estiver vazia
     */
    public CustoConjuntoResultado calcularCustoConjunto(List<ComponenteConjunto> componentes) {
        if (componentes == null || componentes.isEmpty()) {
            throw new RegraNegocioException("Conjunto sem componentes com quantidade aplicada válida");
        }

        BigDecimal custoPresente = BigDecimal.ZERO;
        BigDecimal custoAvp = BigDecimal.ZERO;
        BigDecimal custoComJuros = BigDecimal.ZERO;

        for (ComponenteConjunto componente : componentes) {
            custoPresente = custoPresente.add(parcela(componente.custoPresente(), componente.quantidadeAplicada()));
            custoAvp = custoAvp.add(parcela(componente.custoAvp(), componente.quantidadeAplicada()));
            custoComJuros = custoComJuros.add(parcela(componente.custoComJuros(), componente.quantidadeAplicada()));
        }

        return new CustoConjuntoResultado(custoPresente, custoAvp, custoComJuros);
    }

    private BigDecimal parcela(BigDecimal custoUnitario, BigDecimal quantidade) {
        if (custoUnitario == null) {
            return BigDecimal.ZERO;
        }
        return custoUnitario.multiply(quantidade).setScale(ESCALA, RoundingMode.HALF_UP);
    }
}
