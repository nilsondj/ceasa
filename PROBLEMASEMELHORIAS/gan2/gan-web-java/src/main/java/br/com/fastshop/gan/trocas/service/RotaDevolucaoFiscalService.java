package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.fiscalsaida.service.IsContribuinteService;
import br.com.fastshop.gan.trocas.domain.RotaEmissaoDevolucao;
import org.springframework.stereotype.Service;

/**
 * Decide qual rota de emissão fiscal a NF de devolução/entrada segue — equivalente a
 * {@code IsContribuinte(...) == .T.} controlando a escolha entre {@code entradaPJ()} e
 * {@code DigNFS2()}. Reaproveita {@link IsContribuinteService} (módulo Fiscal Saída) em vez de
 * duplicar a regra. Ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Geração da NF de
 * devolução/entrada".
 */
@Service
public class RotaDevolucaoFiscalService {

    private final IsContribuinteService isContribuinteService;

    public RotaDevolucaoFiscalService(IsContribuinteService isContribuinteService) {
        this.isContribuinteService = isContribuinteService;
    }

    public RotaEmissaoDevolucao determinar(TipoPessoa tipoPessoa, String inscricaoEstadual, boolean isento,
                                            boolean modoPaf, boolean operadorLogistico) {
        boolean contribuinte = isContribuinteService.isContribuinte(
                tipoPessoa, inscricaoEstadual, isento, modoPaf, operadorLogistico);
        return contribuinte ? RotaEmissaoDevolucao.ENTRADA_FISCAL_COMPLETA
                : RotaEmissaoDevolucao.NF_SERIE_2_SIMPLIFICADA;
    }
}
