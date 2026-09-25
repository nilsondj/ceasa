package br.com.fastshop.gan.fiscalentrada.service;

import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Tradução em tela de {@code EDIDISP.DSTATUS}/{@code EDIASPACK} — equivalente a
 * {@code cm_most_estoq.prg:754-769}. Ver
 * docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "DSTATUS — valores
 * confirmados por uso em tela".
 */
@Service
public class StatusDisponibilidadeEdiService {

    /**
     * @param diasPack {@code EDIASPACK}, via {@code PegaDiasPack()} — {@code 0} sobrepõe todas as
     *                 outras regras
     */
    public String texto(int dstatus, LocalDate dataNegociada, int diasPack) {
        if (diasPack == 0) {
            return "Venda Bloqueada (Pack 0)";
        }
        if (dstatus == 0 || dstatus > 3) {
            return "Nao Liberado !!!";
        }
        if (dstatus == 1) {
            return "Liberada p/Venda";
        }
        if (dstatus == 2) {
            if (dataNegociada == null) {
                return "Venda Bloqueada";
            }
            return "Venda c/Previsao de Entrega para " + dataNegociada.plusDays(diasPack);
        }
        return "Quant.Limitada p/Venda";
    }
}
