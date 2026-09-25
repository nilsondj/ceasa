package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import org.springframework.stereotype.Service;

/**
 * Equivalente à checagem {@code if lAutom .and. C1 != "AG"} de {@code Reg_NF_Estoq}
 * (`ganlib1.prg:75339-75342`) — entrada manual (`EST7_1A`) e automática/EDI compartilham a mesma
 * função de entrada, mas **entrada automática só aceita `TTIPDOC = "AG"`**; `"CG"` só pode ser
 * lançado manualmente. Ver docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 2.
 */
@Service
public class RestricaoTipoDocumentoAutomaticoService {

    public boolean permiteLancamento(boolean automatico, TipoDocumentoEntrada tipoDocumento) {
        if (automatico) {
            return tipoDocumento == TipoDocumentoEntrada.AG;
        }
        return true;
    }
}
