package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.OrigemEntradaFiscal;
import br.com.fastshop.gan.fiscalentrada.domain.TipoRegistroEntrada;
import org.springframework.stereotype.Service;

/**
 * A escolha entre {@code ERECOMP} (movimenta estoque) e {@code EREMAT_CP} (só livro fiscal) —
 * modelada explicitamente como uma decisão de **caminho de processamento na entrada do fluxo**,
 * não como uma condição por item (recomendação #4 do índice do módulo). O legado implementa isso
 * chamando {@code Reg_NF_Ent_LF} (grava sempre {@code EREMAT_CP}) a partir de seis pontos
 * distintos do sistema, todos representando documentos que por natureza não movimentam estoque
 * físico (frete, conhecimento de transporte, retorno de armazém). Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 4.
 */
@Service
public class DecisaoRegistroFiscalEntradaService {

    public TipoRegistroEntrada determinar(OrigemEntradaFiscal origem) {
        return switch (origem) {
            case FLUXO_PADRAO_COMPRA_DEVOLUCAO -> TipoRegistroEntrada.ERECOMP;
            case MENU_MANUAL_LIVRO_FISCAL, RETORNO_ARMAZEM, FRETE_SEPARADO, CONHECIMENTO_TRANSPORTE,
                    IMPORTACAO_XML_AUTOMATICA, INTEGRACAO_TMS -> TipoRegistroEntrada.EREMAT_CP;
        };
    }
}
