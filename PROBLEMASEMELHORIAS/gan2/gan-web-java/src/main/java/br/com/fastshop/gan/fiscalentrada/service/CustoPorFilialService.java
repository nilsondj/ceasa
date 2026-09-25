package br.com.fastshop.gan.fiscalentrada.service;

import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code lCusto_por_Filial := ecreposuf->RUFIL $ Regua("_FILCUSTOREP_EXC")}
 * (`rcusto.prg:622,1507,2065`, RFS37004) — a decisão de granularidade de custo de reposição
 * (por UF vs. por UF+filial) é avaliada **registro a registro** de {@code ECREPOSUF}, não por um
 * flag global único. Ver docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 1.
 */
@Service
public class CustoPorFilialService {

    public boolean custoPorFilial(String filial, Set<String> filiaisExcecao) {
        return filiaisExcecao.contains(filial);
    }
}
