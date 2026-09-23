package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.domain.ContextoCfopVenda;
import br.com.fastshop.gan.parametros.domain.ResultadoCfop;
import org.springframework.stereotype.Service;

/**
 * Determinação de CFOP de uma venda — equivalente a {@code acfop()} (`ganlib5.prg:5397-5471`). Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Determinação do CFOP/NOP
 * de uma operação", subseção {@code acfop()}.
 */
@Service
public class DeterminacaoCfopVendaService {

    private static final String CFOP_ZFM_CONTRIBUINTE = "6110";
    private static final String CFOP_INTERESTADUAL_VM_ST_CONVENIO = "6403";
    private static final String CFOP_INTERESTADUAL_CONTRIBUINTE = "6102";
    private static final String CFOP_INTERESTADUAL_NAO_CONTRIBUINTE = "6108";
    private static final String CFOP_INTERNA_COM_ST = "5405";
    private static final String CFOP_INTERNA_SEM_ST = "5102";
    /** Sufixo alternativo do projeto "BGS2022", restrito à filial {@code "01"}
     *  (`ganlib5.prg:5459-5465`). */
    private static final String CFOP_INTERNA_SEM_ST_BGS2022 = "5104";
    private static final String FILIAL_BGS2022 = "01";

    private final ReguaService regua;

    public DeterminacaoCfopVendaService(ReguaService regua) {
        this.regua = regua;
    }

    public ResultadoCfop determinar(ContextoCfopVenda ctx) {
        boolean mesmoEstado = ctx.ufFilial().equals(ctx.ufCliente());
        if (!mesmoEstado) {
            return determinarInterestadual(ctx);
        }
        return determinarInterna(ctx);
    }

    private ResultadoCfop determinarInterestadual(ContextoCfopVenda ctx) {
        boolean zonaFrancaManaus = regua.contemValor("_zfmalc", ctx.cidadeCliente());
        if (zonaFrancaManaus && ctx.contribuinte()) {
            return new ResultadoCfop(CFOP_ZFM_CONTRIBUINTE, "ZFM_CONTRIBUINTE");
        }
        if (!ctx.contribuinte()) {
            return new ResultadoCfop(CFOP_INTERESTADUAL_NAO_CONTRIBUINTE, "INTERESTADUAL_NAO_CONTRIBUINTE");
        }
        boolean vmComStEConvenio = "VM".equals(ctx.tipoMovimento())
                && ctx.comSubstituicaoTributaria() && ctx.temConvenioIcms();
        if (vmComStEConvenio) {
            return new ResultadoCfop(CFOP_INTERESTADUAL_VM_ST_CONVENIO, "INTERESTADUAL_VM_ST_CONVENIO");
        }
        return new ResultadoCfop(CFOP_INTERESTADUAL_CONTRIBUINTE, "INTERESTADUAL_CONTRIBUINTE");
    }

    private ResultadoCfop determinarInterna(ContextoCfopVenda ctx) {
        if (ctx.comSubstituicaoTributaria()) {
            return new ResultadoCfop(CFOP_INTERNA_COM_ST, "INTERNA_COM_ST");
        }
        boolean bgs2022 = FILIAL_BGS2022.equals(ctx.filialVenda()) && regua.contemValor("_BGS2022", "SIM");
        if (bgs2022) {
            return new ResultadoCfop(CFOP_INTERNA_SEM_ST_BGS2022, "INTERNA_SEM_ST_BGS2022");
        }
        return new ResultadoCfop(CFOP_INTERNA_SEM_ST, "INTERNA_SEM_ST");
    }
}
