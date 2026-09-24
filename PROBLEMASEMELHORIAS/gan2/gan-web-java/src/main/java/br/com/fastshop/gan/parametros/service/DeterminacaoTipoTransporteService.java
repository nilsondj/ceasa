package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.TipoTransporte;
import org.springframework.stereotype.Service;

/**
 * Determina o tipo de transporte do pedido — equivalente a {@code FindTipTransp()}
 * (`ganlib1.prg:81790-81843`). Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.3.
 *
 * <p><b>Replicação literal não corrigida</b>: a classificação FTC vs. FTT tem lógica **assimétrica**
 * entre os dois ramos — quando a transportadora do item está preenchida, achar em
 * {@code ECIDENTCEP} resulta em FTC; quando está vazia, achar a transportadora de retirada em
 * {@code SCADGER} resulta em FTT (o oposto do primeiro ramo). A própria Fase 2 marcou essa
 * assimetria como "[VALIDAÇÃO HUMANA RECOMENDADA]", não como bug confirmado — por isso é replicada
 * tal como está, não corrigida por suposição. Ver decisão de design no README.
 */
@Service
public class DeterminacaoTipoTransporteService {

    public TipoTransporte determinar(boolean transportadoraDoPedidoEhFastShop, boolean transportadoraDoItemPreenchida,
                                      boolean transportadoraDoItemEncontradaEmEcidentcep,
                                      boolean transportadoraRetiradaEncontradaEmScadger) {
        if (transportadoraDoPedidoEhFastShop) {
            return TipoTransporte.FP;
        }
        if (transportadoraDoItemPreenchida) {
            return transportadoraDoItemEncontradaEmEcidentcep ? TipoTransporte.FTC : TipoTransporte.FTT;
        }
        return transportadoraRetiradaEncontradaEmScadger ? TipoTransporte.FTT : TipoTransporte.FTC;
    }
}
