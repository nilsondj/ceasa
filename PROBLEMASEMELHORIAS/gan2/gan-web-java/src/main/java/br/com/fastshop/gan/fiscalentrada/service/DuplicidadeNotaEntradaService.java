package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ClassificacaoDuplicidadeEntrada;
import org.springframework.stereotype.Service;

/**
 * Equivalente à checagem de nota fiscal duplicada de {@code Reg_NF_Estoq} (`ganlib1.prg:75739-
 * 75760`): antes de gravar, varre {@code ERENT} por mesmo fornecedor e classifica em dois níveis
 * de severidade. Ver docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 2 ("Nota
 * fiscal duplicada").
 */
@Service
public class DuplicidadeNotaEntradaService {

    /**
     * @param mesmoFornecedorNaoCancelada existe nota não cancelada do mesmo fornecedor
     * @param mesmaSerie                  a nota conflitante tem a mesma série da que está sendo lançada
     * @param mesmoCfop                   a nota conflitante tem o mesmo CFOP
     * @param permiteRepeticaoRegua       régua {@code _PERMITE_NF_REPET} ligada — bloqueio passa a
     *                                    exigir também mesmo CFOP, não só mesma série
     */
    public ClassificacaoDuplicidadeEntrada classificar(boolean mesmoFornecedorNaoCancelada, boolean mesmaSerie,
                                                         boolean mesmoCfop, boolean permiteRepeticaoRegua) {
        if (!mesmoFornecedorNaoCancelada) {
            return ClassificacaoDuplicidadeEntrada.OK;
        }
        boolean bloqueado = mesmaSerie && (!permiteRepeticaoRegua || mesmoCfop);
        if (bloqueado) {
            return ClassificacaoDuplicidadeEntrada.BLOQUEADO;
        }
        if (!mesmaSerie) {
            return ClassificacaoDuplicidadeEntrada.AVISO;
        }
        return ClassificacaoDuplicidadeEntrada.OK;
    }
}
