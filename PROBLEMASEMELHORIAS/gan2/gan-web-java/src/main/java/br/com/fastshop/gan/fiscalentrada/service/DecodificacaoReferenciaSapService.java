package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ReferenciaSapDecodificada;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao parser de posição fixa de {@code atualizabasectb.prg:69-77}. Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 2.3.
 *
 * <p><b>Sutileza replicada literalmente</b>: a chave usada para buscar {@code ERENT} insere
 * **3 espaços em branco** entre filial e número de documento; a chave para {@code FRSAID} não
 * tem esse preenchimento — a origem exata desse campo de 3 posições não foi confirmada pela Fase
 * 2 (marcado {@code [INFERÊNCIA]} na fonte).
 */
@Service
public class DecodificacaoReferenciaSapService {

    public ReferenciaSapDecodificada decodificar(String referencia) {
        String prefixo = referencia.substring(0, 2);
        String empresa = referencia.substring(2, 3);
        String filial = referencia.substring(3, 5);
        String numeroDocumento = referencia.substring(5, 11);
        String serie = referencia.substring(11, 13);
        return new ReferenciaSapDecodificada(prefixo, empresa, filial, numeroDocumento, serie);
    }

    /** Chave de busca em {@code ERENT} — com os 3 espaços em branco entre filial e documento. */
    public String chaveErent(ReferenciaSapDecodificada referencia) {
        return referencia.empresa() + referencia.filial() + "   "
                + referencia.numeroDocumento() + referencia.serie();
    }

    /** Chave de busca em {@code FRSAID} — sem o preenchimento usado na chave de {@code ERENT}. */
    public String chaveFrsaid(ReferenciaSapDecodificada referencia) {
        return referencia.empresa() + referencia.filial()
                + referencia.numeroDocumento() + referencia.serie();
    }
}
