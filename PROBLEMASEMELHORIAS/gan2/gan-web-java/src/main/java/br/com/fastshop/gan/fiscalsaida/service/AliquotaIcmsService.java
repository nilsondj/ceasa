package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Alíquota de ICMS aplicável a um item — equivalente a {@code my_aicm(cCodpro, cUfOrig, cUfDest, ...)}
 * (`duas_calc_icmspro.prg:403-585`). Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md,
 * seção 2.1.
 *
 * <p>As consultas a {@code FICMS} (alíquota interestadual cadastrada) e {@code FICM_EXC} (exceção
 * por produto+UF) não são modeladas nesta versão — recebidas já resolvidas por quem chama
 * ({@link #resolver}), já que são tabelas de cadastro fiscal fora do escopo desta primeira leva
 * (ver README).
 */
@Service
public class AliquotaIcmsService {

    private static final BigDecimal ALIQUOTA_RJ = new BigDecimal("20");
    private static final BigDecimal ALIQUOTA_BA_GO = new BigDecimal("17");
    private static final BigDecimal ALIQUOTA_PADRAO = new BigDecimal("18");
    /** Resolução do Senado 69/2012 — alíquota interestadual para bens/mercadorias importados. */
    private static final BigDecimal ALIQUOTA_IMPORTADO_INTERESTADUAL = new BigDecimal("4");
    private static final Set<String> UFS_17 = Set.of("BA", "GO");

    /**
     * @param ufOrigem                UF de origem da mercadoria
     * @param interestadual           {@code true} quando {@code ufOrigem != ufDestino}
     * @param produtoImportado        situação tributária de origem em {1,2,3,8}
     *                                ({@code retCodSitTribOrig})
     * @param aliquotaExcecaoFicmExc  {@code FICM_EXC->EICM}, quando cadastrada (sobrepõe tudo,
     *                                exceto a regra de importado interestadual); {@code null} se
     *                                não houver exceção cadastrada
     * @param aliquotaCadastradaFicms {@code FICMS} por produto+UF ou UF-genérico; {@code null} se
     *                                não houver registro
     */
    public BigDecimal resolver(String ufOrigem, boolean interestadual, boolean produtoImportado,
                                BigDecimal aliquotaExcecaoFicmExc, BigDecimal aliquotaCadastradaFicms) {
        if (produtoImportado && interestadual) {
            return ALIQUOTA_IMPORTADO_INTERESTADUAL;
        }
        if (aliquotaExcecaoFicmExc != null) {
            return aliquotaExcecaoFicmExc;
        }
        if (aliquotaCadastradaFicms != null) {
            return aliquotaCadastradaFicms;
        }
        return aliquotaBase(ufOrigem);
    }

    /** Alíquota-base "chute" antes de olhar qualquer tabela de exceções. */
    public BigDecimal aliquotaBase(String ufOrigem) {
        if ("RJ".equals(ufOrigem)) {
            return ALIQUOTA_RJ;
        }
        if (UFS_17.contains(ufOrigem)) {
            return ALIQUOTA_BA_GO;
        }
        return ALIQUOTA_PADRAO;
    }
}
