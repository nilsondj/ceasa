package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Fator de redução/ampliação da base de cálculo do ICMS — equivalente a {@code abc_icm(cSKU,
 * cUF_Orig, cUF_Dest, ...)} (`ganlib1.prg:2815-2911`). Devolve um coeficiente multiplicador, não
 * um percentual. Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 2.2.
 *
 * <p><b>Fora desta versão</b> (ver README): o bloco {@code lNovoCalculo}
 * (`ganlib1.prg:2838-2864`), que usa exceções específicas por alíquota interestadual de 7%/12%
 * (`ficm_exc->ebc_7`/`ebc_12`) para permitir redução de base mesmo em vendas interestaduais para
 * não contribuinte — não modelado por depender de {@code FICM_EXC}, tabela de cadastro fiscal
 * fora do escopo desta leitura. {@link #calcular} replica apenas a regra geral (retorna fator 1
 * nesse cenário, salvo indicação explícita do chamador via {@code excecaoReducaoInterestadualAplicavel}).
 */
@Service
public class FatorReducaoBaseIcmsService {

    private static final BigDecimal CEM = new BigDecimal("100");

    /**
     * @param percentualEbc  {@code FICM_EXC->EBC} — {@code null} ou {@code {0,100}} = sem redução
     * @param produtoImune   {@code EhProdutoImuneICMS} já resolvido — zera o fator
     * @param filialEspecialSemReducao  filiais {@code 2F}/{@code 2G} (CD Espírito Santo
     *                       Atacadista) — sempre fator 1, regra de filial específica
     * @param vendaInterestadualParaNaoContribuinte  {@code cUF_Dest <> cUF_Orig} e cliente não
     *                       contribuinte — zera a redução de base cadastrada localmente, salvo
     *                       exceção explícita
     * @param excecaoReducaoInterestadualAplicavel  {@code true} quando existe exceção cadastrada
     *                       ({@code ebc_7}/{@code ebc_12}) que reintroduz a redução mesmo em venda
     *                       interestadual — resolvido pelo chamador, ver nota de escopo da classe
     */
    public BigDecimal calcular(BigDecimal percentualEbc, boolean produtoImune, boolean filialEspecialSemReducao,
                                boolean vendaInterestadualParaNaoContribuinte,
                                boolean excecaoReducaoInterestadualAplicavel) {
        if (produtoImune) {
            return BigDecimal.ZERO;
        }
        if (filialEspecialSemReducao) {
            return BigDecimal.ONE;
        }
        if (vendaInterestadualParaNaoContribuinte && !excecaoReducaoInterestadualAplicavel) {
            return BigDecimal.ONE;
        }
        if (percentualEbc == null || percentualEbc.signum() == 0 || percentualEbc.compareTo(CEM) == 0) {
            return BigDecimal.ONE;
        }
        if (percentualEbc.compareTo(CEM) < 0) {
            return CEM.subtract(percentualEbc).divide(CEM, 6, RoundingMode.HALF_UP);
        }
        return percentualEbc.divide(CEM, 6, RoundingMode.HALF_UP);
    }
}
