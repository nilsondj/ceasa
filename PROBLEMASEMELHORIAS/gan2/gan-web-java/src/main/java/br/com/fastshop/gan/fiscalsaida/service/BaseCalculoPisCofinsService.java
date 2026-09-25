package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.RegraExclusaoIcmsBasePisCofins;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoPisCofins;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Base de cálculo e valor de PIS/COFINS por item — equivalente a
 * {@code Calculo_Base_Pis_Cofins_Sai()} (`ganlib5.prg:57687-57922`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seções 6.2 e 6.3.
 *
 * <p>{@code vOutro} (encargos + despesa de serviço + ICMS-ST do item + IPI, com múltiplas
 * exceções condicionais por tipo de documento/filial descritas na Fase 2) é recebido já composto
 * pelo chamador — a montagem completa de {@code vOutro} não é modelada nesta versão (ver README).
 */
@Service
public class BaseCalculoPisCofinsService {

    private static final BigDecimal CEM = new BigDecimal("100");

    private final ArredondamentoFiscalService arredondamento;

    public BaseCalculoPisCofinsService(ArredondamentoFiscalService arredondamento) {
        this.arredondamento = arredondamento;
    }

    /**
     * @param regra                  resolvida externamente por quem chama (equivalente a
     *                                {@code fRegra_Vigente_Atual_Sai()}) — ver nota de risco em
     *                                {@link RegraExclusaoIcmsBasePisCofins}
     * @param vIcmsRetidoOuEfetivo    usado apenas na regra 2: ICMS "efetivo" (Convênio 52) quando
     *                                houver, senão ICMS substituto + ICMS-ST retido
     */
    public ResultadoPisCofins calcular(RegraExclusaoIcmsBasePisCofins regra, BigDecimal vProd, BigDecimal vFrete,
                                        BigDecimal vOutro, BigDecimal vIcmsProprio, BigDecimal vIcmsUfDestino,
                                        BigDecimal vFcpUfDestino, BigDecimal vIcmsRetidoOuEfetivo,
                                        BigDecimal aliquotaPis, BigDecimal aliquotaCofins) {
        BigDecimal base = switch (regra) {
            case SEM_EXCLUSAO -> vProd.add(vFrete).add(vOutro);
            case EXCLUI_ICMS_PROPRIO_E_DIFAL -> vProd.add(vFrete).add(vOutro)
                    .subtract(vIcmsProprio).subtract(vIcmsUfDestino).subtract(vFcpUfDestino);
            case EXCLUI_ICMS_PROPRIO_DIFAL_E_RETIDO -> vProd.add(vFrete).add(vOutro)
                    .subtract(vIcmsProprio).subtract(vIcmsUfDestino).subtract(vIcmsRetidoOuEfetivo)
                    .subtract(vFcpUfDestino);
        };
        base = arredondamento.arredondarPadrao(base, 2);

        BigDecimal valorPis = arredondamento.arredondarPadrao(
                base.multiply(aliquotaPis).divide(CEM, 10, RoundingMode.HALF_UP), 2);
        BigDecimal valorCofins = arredondamento.arredondarPadrao(
                base.multiply(aliquotaCofins).divide(CEM, 10, RoundingMode.HALF_UP), 2);

        return new ResultadoPisCofins(base, valorPis, base, valorCofins);
    }
}
