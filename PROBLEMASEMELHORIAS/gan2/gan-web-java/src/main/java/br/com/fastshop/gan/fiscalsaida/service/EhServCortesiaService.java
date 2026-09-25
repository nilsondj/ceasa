package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Bloqueio de emissão para serviço de cortesia (valor simbólico) — equivalente a
 * {@code EhServCortesia(FRSERV->GCODS, FRSERV->GVRSERV)} (`ganlib3.prg:6833-6843`). Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, "Fluxo de geração de NFS-e/RPS",
 * item 1.
 *
 * <p><b>Decisão de design</b>: a Fase 2 (ponto de validação #8) documenta que o mesmo parâmetro
 * {@code _GI_VLR_EMITE_RPS} é checado em pelo menos 3 pontos distintos do legado
 * (`EhServCortesia`, `GeraDadosRPS`, `GI_EmiteRPS`), cada um combinando a checagem de valor com
 * uma condição adicional diferente. Esta classe replica apenas a condição de
 * {@code EhServCortesia} (prefixo {@code "GY"} + régua {@code _SUPORTEDIG}); as demais
 * variantes (prefixo de certificado, ausência de condição extra) ficam para quem orquestrar os
 * respectivos fluxos — unificar as três não é decisão desta reescrita sem validação de negócio.
 */
@Service
public class EhServCortesiaService {

    /**
     * @param codigoServicoNaReguaSuporteDigital  equivalente a
     *                             {@code prefixoNaRegua("_SUPORTEDIG", FRSERV->GCODS)}
     *                             (códigos de Suporte Digital, tipicamente prefixo {@code "GY"}),
     *                             já resolvido pelo chamador via {@code ReguaService}
     * @param valorServico         {@code FRSERV->GVRSERV}
     * @param valorLimiteEmiteRps  régua {@code _GI_VLR_EMITE_RPS}
     */
    public boolean ehCortesia(boolean codigoServicoNaReguaSuporteDigital, BigDecimal valorServico,
                               BigDecimal valorLimiteEmiteRps) {
        return codigoServicoNaReguaSuporteDigital && valorServico.compareTo(valorLimiteEmiteRps) <= 0;
    }
}
