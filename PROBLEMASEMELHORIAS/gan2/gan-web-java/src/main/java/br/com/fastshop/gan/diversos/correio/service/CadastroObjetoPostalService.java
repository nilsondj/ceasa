package br.com.fastshop.gan.diversos.correio.service;

import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Pré-cadastro de um objeto postal — equivalente ao fluxo de carga de faixas de `gan_1.prg`
 * (`gan_1.prg:16960-17027`). Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 2.1.
 *
 * <p><b>Replicação literal</b>: se já existe um objeto com o mesmo número sequencial **na mesma
 * filial**, o cadastro só é aceito para atualizar a validade de um registro ainda não utilizado
 * (disponível e sem validade); caso contrário é ignorado silenciosamente, sem alerta individual —
 * mesmo comportamento do legado (`lFlag:=.f.`).
 */
@Service
public class CadastroObjetoPostalService {

    private final ObjetoPostalRepository repository;

    public CadastroObjetoPostalService(ObjetoPostalRepository repository) {
        this.repository = repository;
    }

    public boolean cadastrar(Long numeroSequencial, String filialObjeto, String tipo, String codigoObjeto,
                              LocalDate validade) {
        var existente = repository.findByNumeroSequencialAndFilialObjeto(numeroSequencial, filialObjeto);
        if (existente.isPresent()) {
            ObjetoPostal objeto = existente.get();
            if (objeto.disponivel() && objeto.getValidade() == null) {
                objeto.setValidade(validade);
                repository.save(objeto);
                return true;
            }
            return false;
        }
        ObjetoPostal novo = new ObjetoPostal();
        novo.setNumeroSequencial(numeroSequencial);
        novo.setFilialObjeto(filialObjeto);
        novo.setTipo(tipo);
        novo.setCodigoObjeto(codigoObjeto);
        novo.setValidade(validade);
        repository.save(novo);
        return true;
    }
}
