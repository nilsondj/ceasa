package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Lista fixa de tipos de documento proibidos de cancelamento de entrada — equivalente a
 * {@code canc_dev.prg:219-222} ("Nao é permitido cancelar documento "+c3, associado a
 * `RFS36934`/"PCR Cancelamentos"). Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 5.1.
 */
@Service
public class TipoDocumentoBloqueadoCancelamentoEntradaService {

    private static final Set<TipoDocumentoEntrada> TIPOS_PROIBIDOS = Set.of(
            TipoDocumentoEntrada.XD, TipoDocumentoEntrada.R2, TipoDocumentoEntrada.W8,
            TipoDocumentoEntrada.J8, TipoDocumentoEntrada.B8, TipoDocumentoEntrada.K8,
            TipoDocumentoEntrada.O8);

    public boolean permiteCancelamento(TipoDocumentoEntrada tipoDocumento) {
        return !TIPOS_PROIBIDOS.contains(tipoDocumento);
    }
}
