package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.TipoServicoNfse;
import org.springframework.stereotype.Service;

/**
 * Decide se a(s) nota(s) fiscal(is) vinculadas a um serviço cancelado devem ser canceladas
 * automaticamente — equivalente a {@code CancServNFServ()} (`lib_nfse.prg:1221-1399`). Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, tabela "Regras de cancelamento por
 * tipo de serviço".
 */
@Service
public class CancelamentoServicoPorTipoService {

    /**
     * @param quantidadeServicosNaMesmaNota  só relevante para {@link TipoServicoNfse#INSTALACAO} —
     *                                       cancela automaticamente apenas quando exatamente 1
     *                                       serviço está vinculado à mesma nota
     */
    public boolean podeCancelarAutomaticamente(TipoServicoNfse tipo, int quantidadeServicosNaMesmaNota) {
        return switch (tipo) {
            case SUPORTE_DIGITAL, NIO, FAST_PRIME -> true;
            case INSTALACAO -> quantidadeServicosNaMesmaNota == 1;
            case OUTRO -> false;
        };
    }
}
