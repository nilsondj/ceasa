package br.com.fastshop.gan.fiscalsaida.service;

import org.springframework.stereotype.Service;

/**
 * Decide se a venda é elegível a DIFAL/Partilha (EC 87/2015) — equivalente a
 * {@code EhPartilha(cMov, lBuscaEnderecoPed, cCodigoCliente, cFilialOrigem, lEmissaoManual,
 * nCidade)} (`ganlib4.prg:63756-63840`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 4.1.
 *
 * <p>Todas as cinco condições devem ser verdadeiras. {@code contribuinte} vem de
 * {@link IsContribuinteService} — já cobre pessoa física automaticamente, já que
 * {@code IsContribuinte} nunca retorna {@code true} para PF.
 */
@Service
public class EhPartilhaService {

    /**
     * @param dataVigente            data atual ≥ régua {@code _TAGXMLPARTILHA}
     * @param interestadual          {@code ufOrigem != ufDestino}
     * @param contribuinte           {@link IsContribuinteService#isContribuinte}
     * @param tipoMovimentoElegivel  régua {@code _MOV_CALC_PARTILHA} ou {@code _MOV_CALC2_PARTILHA}
     * @param retiradaEmLojaV400     {@code NFe_V400EhRetira} — venda com retirada em loja em NFe
     *                               versão 4.00 nunca é elegível a partilha
     */
    public boolean aplicavel(boolean dataVigente, boolean interestadual, boolean contribuinte,
                              boolean tipoMovimentoElegivel, boolean retiradaEmLojaV400) {
        return dataVigente && interestadual && !contribuinte && tipoMovimentoElegivel && !retiradaEmLojaV400;
    }
}
