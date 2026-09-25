package br.com.fastshop.gan.fiscalentrada.service;

import org.springframework.stereotype.Service;

/**
 * Regra genérica de homogeneidade de carga — usada tanto para "Crossdocking" quanto para "possui
 * número de série" (`gan_1.prg:665-699`): a **primeira** NF agendada na carga define o valor do
 * atributo; NFs seguintes com valor divergente são rejeitadas. Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 1.3.
 */
@Service
public class HomogeneidadeAtributoCargaService {

    /**
     * @param cargaJaDefiniuAtributo {@code false} quando esta é a primeira NF da carga (nada a
     *                                comparar ainda)
     */
    public boolean compativel(boolean cargaJaDefiniuAtributo, boolean atributoDaCarga, boolean atributoDaNovaNf) {
        if (!cargaJaDefiniuAtributo) {
            return true;
        }
        return atributoDaCarga == atributoDaNovaNf;
    }
}
