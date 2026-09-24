package br.com.fastshop.gan.fiscalsaida.service;

import org.springframework.stereotype.Service;

/**
 * Decide se um item está sujeito a ICMS-ST — equivalente a {@code TemICMS_ST(...)}
 * (`ganlib5.prg:33181-33224`) e {@code asubtrib(pst, pstuf, lVendaInterest)}
 * (`ganlib1.prg:2917-2941`). Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 3.1.
 *
 * <p><b>Fora desta versão</b> (ver README): a checagem de convênio/protocolo de ICMS-ST entre UFs
 * para transferências interestaduais ({@code Apl_ST_Transf_Interest}, tabelas
 * {@code TABCONVPROTICMSST}/{@code TABPRONAOAPLIC}/{@code TABNCM}) e a relação exata entre
 * {@code IsContribuinte} e a aplicabilidade de ST — a Fase 2 documenta que "a regra depende de"
 * {@code IsContribuinte}, mas não formaliza uma condição booleana explícita conectando os dois;
 * recebida como flag já resolvida pelo chamador para não fabricar uma regra sem fonte confirmada.
 */
@Service
public class DeterminacaoAplicabilidadeIcmsStService {

    /**
     * @param temExcecaoCadastrada  {@code FICM_EXC} tem {@code esubtrib > 0} ou {@code emarg > 0}
     *                              para o produto+UF
     * @param temCargaLiquida       {@code ficm_exc->eclintra} parametrizada — dispensa o ICMS-ST
     * @param produtoImune          {@code EhProdutoImuneICMS} já resolvido — zera a aplicação
     */
    public boolean aplicavel(boolean temExcecaoCadastrada, boolean temCargaLiquida, boolean produtoImune) {
        if (produtoImune) {
            return false;
        }
        if (temCargaLiquida) {
            return false;
        }
        return temExcecaoCadastrada;
    }
}
