package br.com.fastshop.gan.fiscalentrada.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code ChkSaldoEDI(cCodProd, nQde)} (`ganlib4.prg:6011-6100`) — o gate de venda
 * no PDV/pré-venda contra o saldo de {@code EDIDISP} (livro-razão de disponibilidade negociada
 * com o fornecedor, não um cadastro de "produtos participantes"). Ver
 * docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "EDIDISP", "Consumo: gate de
 * venda no PDV/pedido".
 *
 * <p><b>Fora desta versão</b>: o caso "produto não encontrado em {@code EDIDISP} para hoje" emite
 * um alerta ("Produto nao encontrado na disponibilidade EDI") mas **não bloqueia** a venda por si
 * só no legado — esse alerta informativo é responsabilidade do chamador, não deste gate booleano.
 */
@Service
public class GateVendaSaldoEdiService {

    /**
     * @param saldoDisponivelTotal              soma de {@code DQTE-DUSADO-DBOLETOS} de todos os
     *                                           registros válidos para hoje
     * @param existeRegistroComLimiteDesativado {@code DLIMITAVF = "N"} em pelo menos um registro —
     *                                           libera a venda mesmo sem saldo confirmado
     */
    public boolean saldoSuficiente(BigDecimal saldoDisponivelTotal, BigDecimal quantidadeSolicitada,
                                    boolean existeRegistroComLimiteDesativado) {
        if (existeRegistroComLimiteDesativado) {
            return true;
        }
        return saldoDisponivelTotal.compareTo(quantidadeSolicitada) >= 0;
    }
}
