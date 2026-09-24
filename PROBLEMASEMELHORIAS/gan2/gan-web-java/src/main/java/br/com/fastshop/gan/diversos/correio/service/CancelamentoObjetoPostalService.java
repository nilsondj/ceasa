package br.com.fastshop.gan.diversos.correio.service;

import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import org.springframework.stereotype.Service;

/**
 * Cancela o vínculo de um objeto postal com um documento de expedição — equivalente à opção "3" do
 * menu de `gan_1.prg:17097-17111`. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 2.2, item 5.
 *
 * <p><b>Replicação literal</b>: zera só os campos de uso (empresa, filial, documento, série, peso,
 * valor, data, romaneio) — **não** zera {@code filialObjeto}/{@code numeroSequencial}/{@code tipo};
 * o objeto permanece pré-cadastrado/reservado logicamente para a mesma filial, exatamente como no
 * legado.
 */
@Service
public class CancelamentoObjetoPostalService {

    public void cancelar(ObjetoPostal objeto) {
        objeto.setEmpresa(null);
        objeto.setFilial(null);
        objeto.setNumeroDocumento(0L);
        objeto.setSerie(null);
        objeto.setPeso(null);
        objeto.setValor(null);
        objeto.setData(null);
        objeto.setRomaneio(null);
    }
}
