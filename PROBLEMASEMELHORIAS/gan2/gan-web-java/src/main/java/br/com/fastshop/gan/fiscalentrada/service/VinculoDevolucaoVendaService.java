package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.AtualizacaoVinculoDevolucao;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao vínculo bidirecional gravado em {@code FRSAID} logo após a emissão de uma NF de
 * devolução de venda (`gan_1.prg:18358-18362`) — o "ponteiro" de devolução-já-feita
 * ({@code FRSAID.SNFENTR}) que complementa a referência já mapeada na Fase 1
 * ({@code ERENT.TDOCFAT/TSERIE_FAT/TFILFAT → FRSAID}). Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 3.2.
 */
@Service
public class VinculoDevolucaoVendaService {

    public AtualizacaoVinculoDevolucao gerarVinculo(long numeroNotaEntradaGerada, String serieNotaEntrada) {
        return new AtualizacaoVinculoDevolucao(numeroNotaEntradaGerada, serieNotaEntrada, false);
    }
}
